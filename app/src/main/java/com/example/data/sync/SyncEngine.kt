package com.example.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import com.example.R
import com.example.data.local.CategoryEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockBookDatabase
import com.example.data.local.StockMovementEntity
import com.example.data.local.SubProductEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.local.SyncState
import com.example.data.preferences.SecureTokenVault
import com.example.data.preferences.UserPreferences
import com.example.data.remote.ApiClientFactory
import com.example.data.remote.AuthPinRequest
import com.example.data.remote.AuthRefreshRequest
import com.example.data.remote.AuthUserDto
import com.example.data.remote.FastApiService
import com.example.data.remote.SyncDeltaRecordDto
import com.example.data.remote.SyncOpDto
import com.example.data.remote.SyncPushRequest
import com.example.domain.InventoryMath
import com.example.ui.components.getBiMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

sealed class SyncOutcome {
    data class Success(val pushed: Int, val pulled: Int, val conflicts: Int) : SyncOutcome()
    data class Skipped(val reason: String) : SyncOutcome()
    data class Error(val message: String) : SyncOutcome()
}

sealed class RemoteAuthResult {
    data class Success(val user: AuthUserDto) : RemoteAuthResult()
    data class InvalidCredentials(val message: String? = null) : RemoteAuthResult()
    data class RateLimited(val message: String? = null) : RemoteAuthResult()
    data class Unavailable(val reason: String? = null) : RemoteAuthResult()
}

/**
 * Serialized offline-first synchronization engine with:
 * - Name + Personal PIN cloud authentication & token vault storage
 * - Multi-batch FIFO push of queued operations with idempotency keys
 * - Optimistic conflict detection (base_version vs server_version)
 * - Exponential backoff retry scheduling
 * - Automatic JWT refresh rotation on 401 for both push and pull
 * - Per-user cursor-paginated delta pull across all synced entity types
 * - Stale-version guard so older deltas never overwrite newer state
 */
class SyncEngine(
    private val context: Context,
    private val db: StockBookDatabase,
    private val prefs: UserPreferences,
    private val tokenVault: SecureTokenVault
) {
    private val mutex = Mutex()

    fun deviceId(): String = runCatching {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "android-device"
    }.getOrDefault("android-device")

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun testConnection(baseUrl: String): Result<String> = runCatching {
        val service = ApiClientFactory.create(baseUrl, { null }, deviceId())
            ?: throw IllegalArgumentException(context.getBiMessage(R.string.msg_sync_invalid_url))
        val res = service.health()
        if (res.isSuccessful) {
            val ver = res.body()?.version ?: "2.0"
            context.getBiMessage(R.string.msg_connected_server, ver)
        } else {
            throw IllegalStateException(context.getBiMessage(R.string.msg_server_http_error, res.code()))
        }
    }

    suspend fun authenticateWithServer(
        fullName: String,
        pin: String,
        serverUrl: String
    ): RemoteAuthResult {
        val service = ApiClientFactory.create(serverUrl, { null }, deviceId())
            ?: return RemoteAuthResult.Unavailable(context.getBiMessage(R.string.msg_sync_invalid_url))
        return try {
            val res = service.continueWithPin(
                AuthPinRequest(
                    full_name = fullName.trim(),
                    pin = pin.trim(),
                    business_name = fullName.trim(),
                    device_id = deviceId()
                )
            )
            when {
                res.isSuccessful && res.body() != null -> {
                    val body = res.body()!!
                    tokenVault.saveTokens(body.user.id, body.access_token, body.refresh_token)
                    RemoteAuthResult.Success(body.user)
                }
                res.code() == 401 -> RemoteAuthResult.InvalidCredentials(parseErrorDetail(res.errorBody()?.string()))
                res.code() == 429 -> RemoteAuthResult.RateLimited(parseErrorDetail(res.errorBody()?.string()))
                else -> RemoteAuthResult.Unavailable("HTTP ${res.code()}")
            }
        } catch (t: Throwable) {
            RemoteAuthResult.Unavailable(t.message)
        }
    }

    suspend fun deleteRemoteAccount(userId: String): Boolean {
        val serverUrl = prefs.settingsFlow.first().serverBaseUrl
        val accessToken = tokenVault.getAccessToken(userId)
        if (serverUrl.isBlank() || accessToken.isNullOrBlank() || !isOnline()) return false
        val service = ApiClientFactory.create(serverUrl, { accessToken }, deviceId()) ?: return false
        return runCatching {
            val response = service.deleteAccount()
            response.isSuccessful
        }.getOrDefault(false)
    }

    suspend fun logoutRemote(userId: String) {
        runCatching {
            val serverUrl = prefs.settingsFlow.first().serverBaseUrl
            val refreshTok = tokenVault.getRefreshToken(userId)
            if (serverUrl.isBlank() || refreshTok.isNullOrBlank() || !isOnline()) return@runCatching
            val service = ApiClientFactory.create(serverUrl, { null }, deviceId()) ?: return@runCatching
            service.logout(AuthRefreshRequest(refreshTok, deviceId()))
        }
    }

    private suspend fun refreshTokensIfNeeded(
        userId: String,
        serverUrl: String,
        currentService: FastApiService
    ): Pair<FastApiService, String>? {
        val refreshTok = tokenVault.getRefreshToken(userId) ?: return null
        if (refreshTok.isBlank()) return null
        val refRes = runCatching {
            currentService.refresh(AuthRefreshRequest(refreshTok, deviceId()))
        }.getOrNull() ?: return null
        if (!refRes.isSuccessful || refRes.body() == null) return null
        val tokens = refRes.body()!!
        tokenVault.saveTokens(userId, tokens.access_token, tokens.refresh_token)
        val refreshedService = ApiClientFactory.create(serverUrl, { tokens.access_token }, deviceId()) ?: return null
        return refreshedService to tokens.access_token
    }

    suspend fun syncNow(): SyncOutcome = mutex.withLock {
        val settings = prefs.settingsFlow.first()
        val userId = settings.activeUserId ?: return SyncOutcome.Skipped(context.getBiMessage(R.string.msg_sync_skipped_no_user))
        if (settings.serverBaseUrl.isBlank()) {
            return SyncOutcome.Skipped(context.getBiMessage(R.string.msg_sync_skipped_offline_mode))
        }
        if (!isOnline()) {
            return SyncOutcome.Skipped(context.getBiMessage(R.string.msg_sync_skipped_no_internet))
        }
        val initialToken = tokenVault.getAccessToken(userId)
        if (initialToken.isNullOrBlank()) {
            return SyncOutcome.Skipped(context.getBiMessage(R.string.msg_sync_skipped_no_token))
        }
        var activeToken: String = initialToken
        var service = ApiClientFactory.create(settings.serverBaseUrl, { activeToken }, deviceId())
            ?: return SyncOutcome.Error(context.getBiMessage(R.string.msg_sync_invalid_url))

        val syncDao = db.syncDao()
        var pushedCount = 0
        var conflictCount = 0
        var pulledCount = 0

        try {
            // 1. Push pending FIFO operations (up to 10 batches per sync run)
            var pushBatches = 0
            while (pushBatches < 10) {
                pushBatches++
                val now = System.currentTimeMillis()
                val readyOps = syncDao.getReadyOps(userId, now, limit = 50)
                if (readyOps.isEmpty()) break

                val req = SyncPushRequest(
                    device_id = deviceId(),
                    operations = readyOps.map {
                        SyncOpDto(
                            client_op_id = it.clientOpId,
                            entity_type = it.entityType,
                            entity_id = it.entityId,
                            operation = it.operation,
                            base_version = it.baseVersion,
                            payload_json = it.payloadJson
                        )
                    }
                )
                var pushRes = service.syncPush(req)
                if (pushRes.code() == 401) {
                    val refreshed = refreshTokensIfNeeded(userId, settings.serverBaseUrl, service)
                    if (refreshed != null) {
                        service = refreshed.first
                        activeToken = refreshed.second
                        pushRes = service.syncPush(req)
                    }
                }
                if (pushRes.isSuccessful && pushRes.body() != null) {
                    val opMap = readyOps.associateBy { it.clientOpId }
                    pushRes.body()!!.results.forEach { r ->
                        val orig = opMap[r.client_op_id] ?: return@forEach
                        when (r.status) {
                            "APPLIED", "DUPLICATE_IGNORED" -> {
                                syncDao.removeOp(userId, r.client_op_id)
                                markEntitySynced(userId, orig.entityType, orig.entityId, r.server_version)
                                pushedCount++
                            }
                            "CONFLICT" -> {
                                conflictCount++
                                syncDao.updateOpState(userId, orig.clientOpId, "CONFLICT", orig.retryCount, Long.MAX_VALUE, r.message)
                                syncDao.upsertConflict(
                                    SyncConflictEntity(
                                        id = UUID.randomUUID().toString(),
                                        userId = userId,
                                        entityType = orig.entityType,
                                        entityId = orig.entityId,
                                        entityTitle = extractTitle(orig.payloadJson, orig.entityType),
                                        baseVersion = orig.baseVersion,
                                        serverVersion = r.server_version ?: (orig.baseVersion + 1),
                                        localPayloadJson = orig.payloadJson,
                                        serverPayloadJson = r.server_payload_json ?: "{}"
                                    )
                                )
                            }
                            else -> {
                                val retries = orig.retryCount + 1
                                val nextAt = System.currentTimeMillis() + InventoryMath.nextBackoffMillis(retries)
                                val state = if (retries >= 6) "FAILED" else "RETRY"
                                syncDao.updateOpState(userId, orig.clientOpId, state, retries, nextAt, r.message ?: r.status)
                            }
                        }
                    }
                    if (readyOps.size < 50) break
                } else {
                    readyOps.forEach { orig ->
                        val retries = orig.retryCount + 1
                        val nextAt = System.currentTimeMillis() + InventoryMath.nextBackoffMillis(retries)
                        syncDao.updateOpState(
                            userId,
                            orig.clientOpId,
                            if (retries >= 6) "FAILED" else "RETRY",
                            retries,
                            nextAt,
                            "HTTP ${pushRes.code()}"
                        )
                    }
                    return SyncOutcome.Error(context.getBiMessage(R.string.msg_sync_push_failed, pushRes.code()))
                }
            }

            // 2. Pull server deltas with per-user cursor & pagination (up to 50 pages)
            var cursor = prefs.getSyncCursor(userId)
            var keepPulling = true
            var guard = 0
            while (keepPulling && guard < 50) {
                guard++
                var pullRes = service.syncPull(cursor, limit = 200)
                if (pullRes.code() == 401) {
                    val refreshed = refreshTokensIfNeeded(userId, settings.serverBaseUrl, service)
                    if (refreshed != null) {
                        service = refreshed.first
                        activeToken = refreshed.second
                        pullRes = service.syncPull(cursor, limit = 200)
                    }
                }
                if (!pullRes.isSuccessful || pullRes.body() == null) break
                val body = pullRes.body()!!
                body.records.forEach { rec ->
                    applyDelta(userId, rec)
                    pulledCount++
                }
                cursor = body.next_cursor
                keepPulling = body.has_more
                prefs.updateSyncCursor(userId, System.currentTimeMillis(), cursor)
            }
            prefs.updateSyncCursor(userId, System.currentTimeMillis(), cursor)
            return SyncOutcome.Success(pushedCount, pulledCount, conflictCount)
        } catch (t: Throwable) {
            return SyncOutcome.Error(t.message ?: context.getBiMessage(R.string.msg_sync_failed))
        }
    }

    private suspend fun markEntitySynced(userId: String, type: String, id: String, serverVersion: Int?) {
        when (type) {
            "product" -> {
                val p = db.productDao().getByIdIncludingDeleted(userId, id) ?: return
                db.productDao().upsert(p.copy(syncStatus = SyncState.SYNCED, version = serverVersion ?: p.version))
            }
            "sub_product" -> {
                val sp = db.subProductDao().getByIdIncludingDeleted(userId, id) ?: return
                db.subProductDao().upsert(sp.copy(syncStatus = SyncState.SYNCED, version = serverVersion ?: sp.version))
            }
            "category" -> {
                val c = db.categoryDao().getById(userId, id) ?: return
                db.categoryDao().upsert(c.copy(syncStatus = SyncState.SYNCED, version = serverVersion ?: c.version))
            }
            "supplier" -> {
                val s = db.supplierDao().getById(userId, id) ?: return
                db.supplierDao().upsert(s.copy(syncStatus = SyncState.SYNCED, version = serverVersion ?: s.version))
            }
            "sale" -> {
                val sale = db.saleDao().getSaleById(userId, id) ?: return
                db.saleDao().upsert(sale.copy(syncStatus = SyncState.SYNCED, version = serverVersion ?: sale.version))
            }
        }
    }

    private suspend fun applyDelta(userId: String, rec: SyncDeltaRecordDto) {
        val obj = runCatching { JSONObject(rec.payload_json) }.getOrNull() ?: return
        when (rec.entity_type) {
            "category" -> {
                val local = db.categoryDao().getById(userId, rec.entity_id)
                if (local != null && local.syncStatus != SyncState.SYNCED) return
                if (local != null && rec.version < local.version) return
                db.categoryDao().upsert(
                    CategoryEntity(
                        id = rec.entity_id,
                        userId = userId,
                        name = obj.optString("name", ""),
                        colorHex = obj.optString("color_hex", "#E17A35"),
                        description = obj.optString("description", ""),
                        version = rec.version,
                        syncStatus = SyncState.SYNCED,
                        deletedAt = rec.deleted_at
                    )
                )
            }
            "supplier" -> {
                val local = db.supplierDao().getById(userId, rec.entity_id)
                if (local != null && local.syncStatus != SyncState.SYNCED) return
                if (local != null && rec.version < local.version) return
                db.supplierDao().upsert(
                    SupplierEntity(
                        id = rec.entity_id,
                        userId = userId,
                        name = obj.optString("name", ""),
                        contactPerson = obj.optString("contact_person", ""),
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        address = obj.optString("address", ""),
                        notes = obj.optString("notes", ""),
                        version = rec.version,
                        syncStatus = SyncState.SYNCED,
                        deletedAt = rec.deleted_at
                    )
                )
            }
            "product" -> {
                val local = db.productDao().getByIdIncludingDeleted(userId, rec.entity_id)
                if (local != null && local.syncStatus != SyncState.SYNCED) return
                if (local != null && rec.version < local.version) return
                db.productDao().upsert(
                    ProductEntity(
                        id = rec.entity_id,
                        userId = userId,
                        categoryId = obj.optString("category_id").takeIf { it.isNotBlank() && it != "null" },
                        supplierId = obj.optString("supplier_id").takeIf { it.isNotBlank() && it != "null" },
                        name = obj.optString("name", ""),
                        unit = obj.optString("unit", "pcs"),
                        costPrice = obj.optDouble("cost_price", 0.0),
                        sellingPrice = obj.optDouble("selling_price", 0.0),
                        currentQty = obj.optDouble("current_qty", 0.0),
                        reorderLevel = obj.optDouble("reorder_level", 5.0),
                        notes = obj.optString("notes", ""),
                        version = rec.version,
                        syncStatus = SyncState.SYNCED,
                        deletedAt = rec.deleted_at
                    )
                )
            }
            "sub_product" -> {
                val local = db.subProductDao().getByIdIncludingDeleted(userId, rec.entity_id)
                if (local != null && local.syncStatus != SyncState.SYNCED) return
                if (local != null && rec.version < local.version) return
                db.subProductDao().upsert(
                    SubProductEntity(
                        id = rec.entity_id,
                        userId = userId,
                        productId = obj.optString("product_id"),
                        name = obj.optString("name", ""),
                        weightValue = obj.optDouble("weight_value", 0.0),
                        weightUnit = obj.optString("weight_unit", "g"),
                        currentQty = obj.optDouble("current_qty", 0.0),
                        oldStockQty = obj.optDouble("old_stock_qty", 0.0),
                        newStockQty = obj.optDouble("new_stock_qty", 0.0),
                        version = rec.version,
                        syncStatus = SyncState.SYNCED,
                        deletedAt = rec.deleted_at
                    )
                )
            }
            "sale" -> {
                val local = db.saleDao().getSaleById(userId, rec.entity_id)
                if (local != null && local.syncStatus != SyncState.SYNCED) return
                if (local != null && rec.version < local.version) return
                val created = obj.optLong("created_at", local?.createdAt ?: System.currentTimeMillis())
                db.saleDao().upsert(
                    SaleEntity(
                        id = rec.entity_id,
                        userId = userId,
                        customerName = obj.optString("customer_name", ""),
                        invoiceNumber = obj.optString("invoice_number", ""),
                        saleDate = obj.optLong("sale_date", created),
                        subtotal = obj.optDouble("subtotal", 0.0),
                        taxAmount = obj.optDouble("tax_amount", 0.0),
                        discountAmount = obj.optDouble("discount_amount", 0.0),
                        totalAmount = obj.optDouble("total_amount", 0.0),
                        paymentMethod = obj.optString("payment_method", "CASH"),
                        paymentStatus = obj.optString("payment_status", "PAID"),
                        notes = obj.optString("notes", ""),
                        version = rec.version,
                        syncStatus = SyncState.SYNCED,
                        createdAt = created,
                        updatedAt = System.currentTimeMillis(),
                        deletedAt = rec.deleted_at
                    )
                )
            }
            "sale_item" -> {
                val local = db.saleDao().getItemById(userId, rec.entity_id)
                val parentSale = db.saleDao().getSaleById(userId, obj.optString("sale_id"))
                if (parentSale != null && parentSale.syncStatus != SyncState.SYNCED) return
                if (rec.deleted_at != null && local != null) return
                db.saleDao().upsertItems(
                    listOf(
                        SaleItemEntity(
                            id = rec.entity_id,
                            userId = userId,
                            saleId = obj.optString("sale_id"),
                            productId = obj.optString("product_id"),
                            productNameSnapshot = obj.optString("product_name", ""),
                            quantity = obj.optDouble("quantity", 0.0),
                            unitPrice = obj.optDouble("unit_price", 1.0),
                            unitCostSnapshot = obj.optDouble("unit_cost", 0.0),
                            lineTotal = obj.optDouble("line_total", 0.0),
                            subProductId = obj.optString("sub_product_id").takeIf { it.isNotBlank() && it != "null" },
                            subProductNameSnapshot = obj.optString("sub_product_name", ""),
                            weightLabelSnapshot = obj.optString("weight_label", "")
                        )
                    )
                )
            }
            "movement" -> {
                db.stockMovementDao().insert(
                    StockMovementEntity(
                        id = rec.entity_id,
                        userId = userId,
                        productId = obj.optString("product_id"),
                        productNameSnapshot = obj.optString("product_name", ""),
                        movementType = obj.optString("movement_type", "IN"),
                        qtyDelta = obj.optDouble("qty_delta", 0.0),
                        qtyBefore = obj.optDouble("qty_before", 0.0),
                        qtyAfter = obj.optDouble("qty_after", 0.0),
                        unitCost = obj.optDouble("unit_cost", 0.0),
                        referenceType = obj.optString("reference_type").takeIf { it.isNotBlank() && it != "null" },
                        referenceId = obj.optString("reference_id").takeIf { it.isNotBlank() && it != "null" },
                        note = obj.optString("note", ""),
                        clientOpId = obj.optString("client_op_id", rec.entity_id),
                        syncStatus = SyncState.SYNCED,
                        createdAt = obj.optLong("created_at", System.currentTimeMillis()),
                        subProductId = obj.optString("sub_product_id").takeIf { it.isNotBlank() && it != "null" },
                        subProductName = obj.optString("sub_product_name", ""),
                        weightLabel = obj.optString("weight_label", "")
                    )
                )
            }
        }
    }

    private fun extractTitle(payloadJson: String, fallback: String): String {
        val obj = runCatching { JSONObject(payloadJson) }.getOrNull()
        return obj?.optString("name")?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun parseErrorDetail(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching { JSONObject(raw).optString("detail").takeIf { it.isNotBlank() } }.getOrNull()
    }
}
