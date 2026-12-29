package com.example.data.repository

import androidx.room.withTransaction
import com.example.R
import com.example.data.io.BackupSnapshot
import com.example.data.io.DataTransferEngine
import com.example.data.local.CategoryEntity
import com.example.data.local.MovementType
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockAlertEntity
import com.example.data.local.StockBookDatabase
import com.example.data.local.StockMovementEntity
import com.example.data.local.SubProductEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncState
import com.example.data.local.UserEntity
import com.example.data.preferences.SecureTokenVault
import com.example.data.preferences.UserPreferences
import com.example.domain.InventoryMath
import com.example.domain.PasswordHasher
import com.example.domain.StockHealth
import com.example.util.LocalizedMessageException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.util.UUID

class StockBookRepository(
    private val db: StockBookDatabase,
    private val prefs: UserPreferences,
    private val tokenVault: SecureTokenVault,
    private val deviceIdProvider: () -> String
) {
    fun observeUsers(): Flow<List<UserEntity>> = db.userDao().observeAllUsers()
    fun observeCategories(userId: String) = db.categoryDao().observeCategories(userId)
    fun observeSuppliers(userId: String) = db.supplierDao().observeSuppliers(userId)
    fun observeProducts(userId: String) = db.productDao().observeProducts(userId)
    fun observeSubProducts(userId: String) = db.subProductDao().observeAllForUser(userId)
    fun observeMovements(userId: String) = db.stockMovementDao().observeMovements(userId)
    fun observeMovementsForProduct(userId: String, productId: String) =
        db.stockMovementDao().observeMovementsForProduct(userId, productId)
    fun observePurchases(userId: String) = db.purchaseDao().observePurchases(userId)
    fun observeSales(userId: String) = db.saleDao().observeSales(userId)
    fun observeAllSaleItems(userId: String) = db.saleDao().observeAllSaleItems(userId)
    fun observeActiveAlerts(userId: String) = db.stockAlertDao().observeActiveAlerts(userId)
    fun observeSyncQueue(userId: String) = db.syncDao().observeQueue(userId)
    fun observePendingCount(userId: String) = db.syncDao().observePendingCount(userId)
    fun observeConflicts(userId: String) = db.syncDao().observeOpenConflicts(userId)

    // ─── Name + Personal PIN Authentication Only ───

    suspend fun continueWithNameAndPin(name: String, pin: String): Result<UserEntity> = runCatching {
        val cleanName = name.trim()
        val cleanPin = pin.trim()
        if (cleanName.length < 2) throw LocalizedMessageException(R.string.err_name_required)
        if (cleanPin.length < 4 || !cleanPin.all { it.isDigit() }) throw LocalizedMessageException(R.string.err_pin_invalid)

        val localEmail = buildLocalEmail(cleanName)
        val existing = db.userDao().getByEmail(localEmail)
        if (existing != null) {
            if (!PasswordHasher.verify(cleanPin, existing.passwordSalt, existing.passwordHash)) {
                throw LocalizedMessageException(R.string.err_pin_incorrect, cleanName)
            }
            val refreshed = existing.copy(fullName = cleanName, updatedAt = System.currentTimeMillis())
            db.userDao().upsert(refreshed)
            prefs.setActiveUserId(refreshed.id)
            return@runCatching refreshed
        }

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(cleanPin, salt)
        val created = UserEntity(
            id = UUID.randomUUID().toString(),
            email = localEmail,
            fullName = cleanName,
            businessName = cleanName,
            passwordHash = hash,
            passwordSalt = salt,
            isRemoteLinked = false
        )
        db.userDao().upsert(created)
        prefs.setActiveUserId(created.id)
        created
    }

    suspend fun resetLocalPin(name: String, newPin: String): Result<UserEntity> = runCatching {
        val cleanName = name.trim()
        val cleanPin = newPin.trim()
        if (cleanName.length < 2) throw LocalizedMessageException(R.string.err_name_required)
        if (cleanPin.length < 4 || !cleanPin.all { it.isDigit() }) throw LocalizedMessageException(R.string.err_pin_invalid)

        val existing = db.userDao().getByEmail(buildLocalEmail(cleanName))
            ?: throw LocalizedMessageException(R.string.err_profile_not_found)
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(cleanPin, salt)
        val updated = existing.copy(
            passwordSalt = salt,
            passwordHash = hash,
            updatedAt = System.currentTimeMillis()
        )
        db.userDao().upsert(updated)
        updated
    }

    private fun buildLocalEmail(name: String): String {
        val slug = name.trim().lowercase()
            .replace(Regex("[^a-z0-9\\u0C00-\\u0C7F]+"), ".")
            .trim('.')
            .ifBlank { "user" }
        return "$slug@mystockbook.local"
    }

    /**
     * Links or creates a verified cloud account locally.
     * If an unlinked local profile with the same normalized name already exists,
     * all of its rows across every table are atomically reassigned to [remoteUserId]
     * so zero existing stock or sales records are lost when upgrading to cloud sync.
     */
    suspend fun linkOrCreateRemoteUser(
        remoteUserId: String,
        fullName: String,
        businessName: String,
        pin: String
    ): UserEntity {
        val cleanName = fullName.trim()
        val cleanBiz = businessName.trim().ifBlank { cleanName }
        val localEmail = buildLocalEmail(cleanName)
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(pin.trim(), salt)
        val now = System.currentTimeMillis()
        var migratedOldId: String? = null

        val user = db.withTransaction {
            val byRemoteId = db.userDao().getById(remoteUserId)
            val byEmail = db.userDao().getByEmail(localEmail)

            if (byRemoteId != null) {
                val updated = byRemoteId.copy(
                    email = localEmail,
                    fullName = cleanName,
                    businessName = cleanBiz,
                    passwordSalt = salt,
                    passwordHash = hash,
                    isRemoteLinked = true,
                    updatedAt = now
                )
                db.userDao().upsert(updated)
                updated
            } else if (byEmail != null && byEmail.id != remoteUserId && !byEmail.isRemoteLinked) {
                val oldId = byEmail.id
                migratedOldId = oldId
                val migrated = byEmail.copy(
                    id = remoteUserId,
                    email = localEmail,
                    fullName = cleanName,
                    businessName = cleanBiz,
                    passwordSalt = salt,
                    passwordHash = hash,
                    isRemoteLinked = true,
                    updatedAt = now
                )
                // Remove old user row first to avoid UNIQUE(email) conflict, then insert with server UUID.
                db.userDao().deleteById(oldId)
                db.userDao().upsert(migrated)
                db.categoryDao().reassignUserId(oldId, remoteUserId)
                db.supplierDao().reassignUserId(oldId, remoteUserId)
                db.productDao().reassignUserId(oldId, remoteUserId)
                db.subProductDao().reassignUserId(oldId, remoteUserId)
                db.stockMovementDao().reassignUserId(oldId, remoteUserId)
                db.purchaseDao().reassignUserId(oldId, remoteUserId)
                db.purchaseDao().reassignItemsUserId(oldId, remoteUserId)
                db.saleDao().reassignUserId(oldId, remoteUserId)
                db.saleDao().reassignItemsUserId(oldId, remoteUserId)
                db.bulkCountDao().reassignUserId(oldId, remoteUserId)
                db.bulkCountDao().reassignItemsUserId(oldId, remoteUserId)
                db.stockAlertDao().reassignUserId(oldId, remoteUserId)
                db.syncDao().reassignQueueUserId(oldId, remoteUserId)
                db.syncDao().reassignConflictsUserId(oldId, remoteUserId)
                migrated
            } else {
                val created = UserEntity(
                    id = remoteUserId,
                    email = localEmail,
                    fullName = cleanName,
                    businessName = cleanBiz,
                    passwordHash = hash,
                    passwordSalt = salt,
                    isRemoteLinked = true,
                    createdAt = now,
                    updatedAt = now
                )
                db.userDao().upsert(created)
                created
            }
        }

        if (migratedOldId != null) {
            prefs.clearSyncCursor(migratedOldId!!)
            enqueueAllUnsyncedForUser(user.id)
        }
        prefs.setActiveUserId(user.id)
        return user
    }

    /**
     * Ensures pre-cloud local records that are not already queued are enqueued for initial sync upload.
     */
    suspend fun enqueueAllUnsyncedForUser(userId: String) {
        db.withTransaction {
            val queuedPairs = db.syncDao().getAllQueueForUser(userId)
                .map { it.entityType to it.entityId }
                .toHashSet()

            db.categoryDao().getAllIncludingDeleted(userId)
                .filter { it.syncStatus != SyncState.SYNCED && ("category" to it.id) !in queuedPairs }
                .forEach { c ->
                    val op = if (c.deletedAt != null) "DELETE" else "CREATE"
                    val payload = JSONObject()
                        .put("name", c.name)
                        .put("color_hex", c.colorHex)
                        .put("description", c.description)
                        .apply { if (c.deletedAt != null) put("deleted_at", c.deletedAt) }
                        .toString()
                    enqueue(userId, "category", c.id, op, 0, payload)
                }

            db.supplierDao().getAllIncludingDeleted(userId)
                .filter { it.syncStatus != SyncState.SYNCED && ("supplier" to it.id) !in queuedPairs }
                .forEach { s ->
                    val op = if (s.deletedAt != null) "DELETE" else "CREATE"
                    val payload = JSONObject()
                        .put("name", s.name)
                        .put("contact_person", s.contactPerson)
                        .put("phone", s.phone)
                        .put("address", s.address)
                        .put("notes", s.notes)
                        .apply { if (s.deletedAt != null) put("deleted_at", s.deletedAt) }
                        .toString()
                    enqueue(userId, "supplier", s.id, op, 0, payload)
                }

            db.productDao().getAllIncludingDeleted(userId)
                .filter { it.syncStatus != SyncState.SYNCED && ("product" to it.id) !in queuedPairs }
                .forEach { p ->
                    if (p.deletedAt != null) {
                        enqueue(userId, "product", p.id, "DELETE", 0, JSONObject().put("deleted_at", p.deletedAt).toString())
                    } else {
                        enqueue(userId, "product", p.id, "CREATE", 0, productPayload(p))
                    }
                }

            db.subProductDao().getAllIncludingDeleted(userId)
                .filter { it.syncStatus != SyncState.SYNCED && ("sub_product" to it.id) !in queuedPairs }
                .forEach { sp ->
                    if (sp.deletedAt != null) {
                        enqueue(userId, "sub_product", sp.id, "DELETE", 0, JSONObject().put("deleted_at", sp.deletedAt).toString())
                    } else {
                        enqueueSubProduct(userId, sp, "CREATE", 0)
                    }
                }

            db.saleDao().getAllForUser(userId)
                .filter { it.syncStatus != SyncState.SYNCED && ("sale" to it.id) !in queuedPairs }
                .forEach { sale ->
                    if (sale.deletedAt != null) {
                        enqueue(userId, "sale", sale.id, "DELETE", 0, JSONObject().put("deleted_at", sale.deletedAt).toString())
                    } else {
                        enqueueSale(userId, sale, "CREATE", 0)
                    }
                }

            db.saleDao().getAllItemsForUser(userId)
                .filter { ("sale_item" to it.id) !in queuedPairs }
                .forEach { item ->
                    enqueueSaleItem(userId, item, "CREATE", 0)
                }

            db.stockMovementDao().getAllForUser(userId)
                .filter { it.syncStatus != SyncState.SYNCED && ("movement" to it.id) !in queuedPairs }
                .forEach { mov ->
                    enqueueMovement(userId, mov)
                }
        }
    }

    suspend fun switchUser(userId: String) {
        if (db.userDao().getById(userId) != null) {
            prefs.setActiveUserId(userId)
        }
    }

    suspend fun logout() {
        val currentId = prefs.settingsFlow.first().activeUserId
        if (currentId != null) {
            tokenVault.clearTokens(currentId)
        }
        prefs.setActiveUserId(null)
    }

    suspend fun deleteLocalAccount(userId: String) {
        db.withTransaction {
            db.categoryDao().clearForUser(userId)
            db.supplierDao().clearForUser(userId)
            db.subProductDao().clearForUser(userId)
            db.productDao().clearForUser(userId)
            db.stockMovementDao().clearForUser(userId)
            db.purchaseDao().clearForUser(userId)
            db.purchaseDao().clearItemsForUser(userId)
            db.saleDao().clearForUser(userId)
            db.saleDao().clearItemsForUser(userId)
            db.bulkCountDao().clearForUser(userId)
            db.bulkCountDao().clearItemsForUser(userId)
            db.stockAlertDao().clearForUser(userId)
            db.syncDao().clearQueueForUser(userId)
            db.syncDao().clearConflictsForUser(userId)
            db.userDao().deleteById(userId)
        }
        tokenVault.clearTokens(userId)
        prefs.setActiveUserId(null)
    }

    // ─── Main Products (total = sum of active subproducts) ───

    suspend fun saveMainProduct(
        userId: String,
        id: String?,
        name: String,
        notes: String = "",
        reorderLevel: Double = 5.0
    ): Result<ProductEntity> = runCatching {
        if (name.isBlank()) throw LocalizedMessageException(R.string.err_product_name_required)
        val existing = id?.let { db.productDao().getById(userId, it) }
        val now = System.currentTimeMillis()
        val currentTotal = if (existing != null) {
            db.subProductDao().getActiveForProduct(userId, existing.id).sumOf { it.currentQty }
        } else 0.0
        val entity = ProductEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            userId = userId,
            categoryId = existing?.categoryId,
            supplierId = existing?.supplierId,
            name = name.trim(),
            unit = existing?.unit ?: "pcs",
            costPrice = existing?.costPrice ?: 0.0,
            sellingPrice = existing?.sellingPrice ?: 0.0,
            currentQty = currentTotal,
            reorderLevel = reorderLevel.coerceAtLeast(0.0),
            notes = notes.trim(),
            version = (existing?.version ?: 0) + 1,
            syncStatus = if (existing == null) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        db.withTransaction {
            db.productDao().upsert(entity)
            evaluateAlertLocked(entity)
            enqueue(
                userId, "product", entity.id,
                if (existing == null) "CREATE" else "UPDATE",
                existing?.version ?: 0,
                productPayload(entity)
            )
        }
        entity
    }

    suspend fun deleteMainProduct(userId: String, productId: String) {
        val existing = db.productDao().getById(userId, productId) ?: return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.subProductDao().getActiveForProduct(userId, productId).forEach { sp ->
                db.subProductDao().upsert(sp.copy(deletedAt = now, updatedAt = now, syncStatus = SyncState.PENDING_DELETE))
                enqueue(userId, "sub_product", sp.id, "DELETE", sp.version, JSONObject().put("deleted_at", now).toString())
            }
            db.productDao().upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncState.PENDING_DELETE))
            db.stockAlertDao().resolveForProduct(userId, productId, now)
            enqueue(userId, "product", productId, "DELETE", existing.version, JSONObject().put("deleted_at", now).toString())
        }
    }

    // ─── SubProducts (weight g/kg, New Stock + Continue with Old Stock) ───

    suspend fun addSubProduct(
        userId: String,
        productId: String,
        subName: String,
        weightValue: Double,
        weightUnit: String,
        initialQty: Double,
        isOldStock: Boolean,
        note: String = ""
    ): Result<SubProductEntity> = runCatching {
        if (subName.isBlank()) throw LocalizedMessageException(R.string.err_subproduct_name_required)
        if (weightValue < 0.0) throw LocalizedMessageException(R.string.err_weight_invalid)
        if (initialQty < 0.0) throw LocalizedMessageException(R.string.err_qty_negative)
        val unit = if (weightUnit.lowercase() == "kg") "kg" else "g"
        val now = System.currentTimeMillis()

        db.withTransaction {
            val product = db.productDao().getById(userId, productId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val entity = SubProductEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                productId = product.id,
                name = subName.trim(),
                weightValue = weightValue,
                weightUnit = unit,
                currentQty = initialQty,
                oldStockQty = if (isOldStock) initialQty else 0.0,
                newStockQty = if (isOldStock) 0.0 else initialQty,
                version = 1,
                syncStatus = SyncState.PENDING_CREATE,
                createdAt = now,
                updatedAt = now
            )
            db.subProductDao().upsert(entity)
            if (initialQty > 0.0) {
                val movType = if (isOldStock) MovementType.OLD_STOCK else MovementType.NEW_STOCK
                val mov = StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    productId = product.id,
                    productNameSnapshot = product.name,
                    movementType = movType,
                    qtyDelta = initialQty,
                    qtyBefore = 0.0,
                    qtyAfter = initialQty,
                    note = note.trim(),
                    clientOpId = UUID.randomUUID().toString(),
                    createdAt = now,
                    subProductId = entity.id,
                    subProductName = entity.name,
                    weightLabel = entity.weightLabel()
                )
                db.stockMovementDao().insert(mov)
                enqueueMovement(userId, mov)
            }
            recomputeMainProductTotalLocked(userId, product.id, now)
            enqueueSubProduct(userId, entity, "CREATE", 0)
            entity
        }
    }

    suspend fun updateSubProductDetails(
        userId: String,
        subProductId: String,
        subName: String,
        weightValue: Double,
        weightUnit: String
    ): Result<SubProductEntity> = runCatching {
        if (subName.isBlank()) throw LocalizedMessageException(R.string.err_subproduct_name_required)
        if (weightValue < 0.0) throw LocalizedMessageException(R.string.err_weight_invalid)
        val unit = if (weightUnit.lowercase() == "kg") "kg" else "g"
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = db.subProductDao().getById(userId, subProductId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val updated = existing.copy(
                name = subName.trim(),
                weightValue = weightValue,
                weightUnit = unit,
                version = existing.version + 1,
                syncStatus = SyncState.PENDING_UPDATE,
                updatedAt = now
            )
            db.subProductDao().upsert(updated)
            enqueueSubProduct(userId, updated, "UPDATE", existing.version)
            updated
        }
    }

    suspend fun deleteSubProduct(userId: String, subProductId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = db.subProductDao().getById(userId, subProductId) ?: return@withTransaction
            db.subProductDao().upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncState.PENDING_DELETE))
            recomputeMainProductTotalLocked(userId, existing.productId, now)
            enqueue(userId, "sub_product", subProductId, "DELETE", existing.version, JSONObject().put("deleted_at", now).toString())
        }
    }

    /**
     * Adds NEW STOCK to the existing subproduct balance without ever overwriting it.
     * Optionally updates weight (g / kg) if provided (> 0).
     */
    suspend fun addNewStock(
        userId: String,
        subProductId: String,
        qtyToAdd: Double,
        note: String = "",
        weightValue: Double? = null,
        weightUnit: String? = null
    ): Result<SubProductEntity> = runCatching {
        if (qtyToAdd <= 0.0) throw LocalizedMessageException(R.string.err_qty_zero)
        if (weightValue != null && weightValue < 0.0) throw LocalizedMessageException(R.string.err_weight_invalid)
        val now = System.currentTimeMillis()
        db.withTransaction {
            val sp = db.subProductDao().getById(userId, subProductId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val product = db.productDao().getById(userId, sp.productId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val before = sp.currentQty
            val after = before + qtyToAdd
            val resolvedWeightVal = if (weightValue != null && weightValue > 0.0) weightValue else sp.weightValue
            val resolvedWeightUnit = when {
                weightValue != null && weightValue > 0.0 && weightUnit != null ->
                    if (weightUnit.lowercase() == "kg") "kg" else "g"
                else -> sp.weightUnit
            }
            val updated = sp.copy(
                weightValue = resolvedWeightVal,
                weightUnit = resolvedWeightUnit,
                currentQty = after,
                newStockQty = sp.newStockQty + qtyToAdd,
                version = sp.version + 1,
                syncStatus = SyncState.PENDING_UPDATE,
                updatedAt = now
            )
            db.subProductDao().upsert(updated)
            val mov = StockMovementEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                productId = product.id,
                productNameSnapshot = product.name,
                movementType = MovementType.NEW_STOCK,
                qtyDelta = qtyToAdd,
                qtyBefore = before,
                qtyAfter = after,
                note = note.trim(),
                clientOpId = UUID.randomUUID().toString(),
                createdAt = now,
                subProductId = sp.id,
                subProductName = sp.name,
                weightLabel = updated.weightLabel()
            )
            db.stockMovementDao().insert(mov)
            recomputeMainProductTotalLocked(userId, product.id, now)
            enqueueSubProduct(userId, updated, "UPDATE", sp.version)
            enqueueMovement(userId, mov)
            updated
        }
    }

    /**
     * Continues with OLD STOCK — retains the existing balance and history intact.
     * If qtyToAdd > 0, adds it into oldStockQty & currentQty; if 0, logs a carry-forward confirmation.
     */
    suspend fun continueWithOldStock(
        userId: String,
        subProductId: String,
        qtyToAdd: Double,
        note: String = ""
    ): Result<SubProductEntity> = runCatching {
        if (qtyToAdd < 0.0) throw LocalizedMessageException(R.string.err_qty_negative)
        val now = System.currentTimeMillis()
        db.withTransaction {
            val sp = db.subProductDao().getById(userId, subProductId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val product = db.productDao().getById(userId, sp.productId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val before = sp.currentQty
            val after = before + qtyToAdd
            val updated = sp.copy(
                currentQty = after,
                oldStockQty = sp.oldStockQty + qtyToAdd,
                version = sp.version + 1,
                syncStatus = SyncState.PENDING_UPDATE,
                updatedAt = now
            )
            db.subProductDao().upsert(updated)
            val mov = StockMovementEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                productId = product.id,
                productNameSnapshot = product.name,
                movementType = MovementType.OLD_STOCK,
                qtyDelta = qtyToAdd,
                qtyBefore = before,
                qtyAfter = after,
                note = note.trim(),
                clientOpId = UUID.randomUUID().toString(),
                createdAt = now,
                subProductId = sp.id,
                subProductName = sp.name,
                weightLabel = sp.weightLabel()
            )
            db.stockMovementDao().insert(mov)
            recomputeMainProductTotalLocked(userId, product.id, now)
            enqueueSubProduct(userId, updated, "UPDATE", sp.version)
            enqueueMovement(userId, mov)
            updated
        }
    }

    // ─── SubProduct Sales (Fast - [qty] +, never negative, exact date & time) ───

    suspend fun recordSubProductSale(
        userId: String,
        subProductId: String,
        qtySold: Double,
        note: String = ""
    ): Result<SaleEntity> = runCatching {
        if (qtySold <= 0.0) throw LocalizedMessageException(R.string.err_qty_zero)
        val now = System.currentTimeMillis()
        db.withTransaction {
            val sp = db.subProductDao().getById(userId, subProductId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val product = db.productDao().getById(userId, sp.productId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)

            if (qtySold > sp.currentQty) {
                throw LocalizedMessageException(R.string.err_insufficient_stock, formatCleanQty(sp.currentQty), sp.weightLabel().ifBlank { product.unit })
            }

            // Deduct FIFO: consume oldStockQty first, then newStockQty
            val oldConsumed = minOf(sp.oldStockQty, qtySold)
            val newConsumed = (qtySold - oldConsumed).coerceAtLeast(0.0)
            val after = (sp.currentQty - qtySold).coerceAtLeast(0.0)
            val updatedSp = sp.copy(
                currentQty = after,
                oldStockQty = (sp.oldStockQty - oldConsumed).coerceAtLeast(0.0),
                newStockQty = (sp.newStockQty - newConsumed).coerceAtLeast(0.0),
                version = sp.version + 1,
                syncStatus = SyncState.PENDING_UPDATE,
                updatedAt = now
            )
            db.subProductDao().upsert(updatedSp)

            val saleId = UUID.randomUUID().toString()
            val sale = SaleEntity(
                id = saleId,
                userId = userId,
                customerName = product.name,
                invoiceNumber = "",
                saleDate = now,
                subtotal = qtySold,
                totalAmount = qtySold,
                paymentMethod = "CASH",
                notes = note.trim(),
                syncStatus = SyncState.PENDING_CREATE,
                createdAt = now,
                updatedAt = now
            )
            val item = SaleItemEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                saleId = saleId,
                productId = product.id,
                productNameSnapshot = product.name,
                quantity = qtySold,
                unitPrice = 1.0,
                unitCostSnapshot = 0.0,
                lineTotal = qtySold,
                subProductId = sp.id,
                subProductNameSnapshot = sp.name,
                weightLabelSnapshot = sp.weightLabel()
            )
            db.saleDao().upsert(sale)
            db.saleDao().upsertItems(listOf(item))

            val mov = StockMovementEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                productId = product.id,
                productNameSnapshot = product.name,
                movementType = MovementType.SALE,
                qtyDelta = -qtySold,
                qtyBefore = sp.currentQty,
                qtyAfter = after,
                referenceType = "sale",
                referenceId = saleId,
                note = note.trim(),
                clientOpId = UUID.randomUUID().toString(),
                createdAt = now,
                subProductId = sp.id,
                subProductName = sp.name,
                weightLabel = sp.weightLabel()
            )
            db.stockMovementDao().insert(mov)
            recomputeMainProductTotalLocked(userId, product.id, now)
            enqueueSubProduct(userId, updatedSp, "UPDATE", sp.version)
            enqueueSale(userId, sale, "CREATE", 0)
            enqueueSaleItem(userId, item, "CREATE", 0)
            enqueueMovement(userId, mov)
            sale
        }
    }

    /**
     * Edits a sale's sold quantity — atomically restores or deducts the exact delta
     * on the subproduct, never allowing negative stock, and updates main product total.
     */
    suspend fun editSaleQuantity(
        userId: String,
        saleItemId: String,
        saleId: String,
        newQty: Double
    ): Result<Unit> = runCatching {
        if (newQty <= 0.0) throw LocalizedMessageException(R.string.err_qty_zero)
        val now = System.currentTimeMillis()
        db.withTransaction {
            val sale = db.saleDao().getSaleById(userId, saleId)
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val items = db.saleDao().getItems(userId, saleId)
            val item = items.firstOrNull { it.id == saleItemId }
                ?: throw LocalizedMessageException(R.string.err_product_not_found)
            val deltaQty = newQty - item.quantity // positive = selling more, negative = returning stock
            if (deltaQty == 0.0) return@withTransaction

            val spId = item.subProductId
            if (spId != null) {
                val sp = db.subProductDao().getById(userId, spId)
                    ?: throw LocalizedMessageException(R.string.err_product_not_found)
                if (deltaQty > 0.0 && sp.currentQty < deltaQty) {
                    throw LocalizedMessageException(R.string.err_insufficient_stock, formatCleanQty(sp.currentQty), sp.weightLabel())
                }
                val after = (sp.currentQty - deltaQty).coerceAtLeast(0.0)
                val updatedSp = if (deltaQty > 0.0) {
                    val oldUsed = minOf(sp.oldStockQty, deltaQty)
                    val newUsed = (deltaQty - oldUsed).coerceAtLeast(0.0)
                    sp.copy(
                        currentQty = after,
                        oldStockQty = (sp.oldStockQty - oldUsed).coerceAtLeast(0.0),
                        newStockQty = (sp.newStockQty - newUsed).coerceAtLeast(0.0),
                        version = sp.version + 1,
                        syncStatus = SyncState.PENDING_UPDATE,
                        updatedAt = now
                    )
                } else {
                    sp.copy(
                        currentQty = after,
                        oldStockQty = sp.oldStockQty + (-deltaQty),
                        version = sp.version + 1,
                        syncStatus = SyncState.PENDING_UPDATE,
                        updatedAt = now
                    )
                }
                db.subProductDao().upsert(updatedSp)
                val mov = StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    productId = item.productId,
                    productNameSnapshot = item.productNameSnapshot,
                    movementType = MovementType.SALE_EDIT,
                    qtyDelta = -deltaQty,
                    qtyBefore = sp.currentQty,
                    qtyAfter = after,
                    referenceType = "sale",
                    referenceId = saleId,
                    clientOpId = UUID.randomUUID().toString(),
                    createdAt = now,
                    subProductId = sp.id,
                    subProductName = sp.name,
                    weightLabel = sp.weightLabel()
                )
                db.stockMovementDao().insert(mov)
                recomputeMainProductTotalLocked(userId, item.productId, now)
                enqueueSubProduct(userId, updatedSp, "UPDATE", sp.version)
                enqueueMovement(userId, mov)
            }

            val updatedItem = item.copy(quantity = newQty, lineTotal = newQty * item.unitPrice)
            db.saleDao().upsertItems(listOf(updatedItem))
            val newTotal = items.sumOf { if (it.id == item.id) updatedItem.lineTotal else it.lineTotal }
            val updatedSale = sale.copy(
                subtotal = newTotal,
                totalAmount = newTotal,
                version = sale.version + 1,
                syncStatus = SyncState.PENDING_UPDATE,
                updatedAt = now
            )
            db.saleDao().upsert(updatedSale)
            enqueueSale(userId, updatedSale, "UPDATE", sale.version)
            enqueueSaleItem(userId, updatedItem, "UPDATE", 0)
        }
    }

    /**
     * Cancels a sale — restores sold quantity back to its subproduct balance,
     * soft-deletes the sale, logs a SALE_CANCEL movement, and updates main product total.
     */
    suspend fun cancelSale(userId: String, saleId: String): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val sale = db.saleDao().getSaleById(userId, saleId) ?: return@withTransaction
            if (sale.deletedAt != null) return@withTransaction
            val items = db.saleDao().getItems(userId, saleId)
            items.forEach { item ->
                val spId = item.subProductId ?: return@forEach
                val sp = db.subProductDao().getById(userId, spId) ?: return@forEach
                val after = sp.currentQty + item.quantity
                val updatedSp = sp.copy(
                    currentQty = after,
                    oldStockQty = sp.oldStockQty + item.quantity,
                    version = sp.version + 1,
                    syncStatus = SyncState.PENDING_UPDATE,
                    updatedAt = now
                )
                db.subProductDao().upsert(updatedSp)
                val mov = StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    productId = item.productId,
                    productNameSnapshot = item.productNameSnapshot,
                    movementType = MovementType.SALE_CANCEL,
                    qtyDelta = item.quantity,
                    qtyBefore = sp.currentQty,
                    qtyAfter = after,
                    referenceType = "sale",
                    referenceId = saleId,
                    clientOpId = UUID.randomUUID().toString(),
                    createdAt = now,
                    subProductId = sp.id,
                    subProductName = sp.name,
                    weightLabel = sp.weightLabel()
                )
                db.stockMovementDao().insert(mov)
                recomputeMainProductTotalLocked(userId, item.productId, now)
                enqueueSubProduct(userId, updatedSp, "UPDATE", sp.version)
                enqueueMovement(userId, mov)
            }
            val deletedSale = sale.copy(
                deletedAt = now,
                updatedAt = now,
                version = sale.version + 1,
                syncStatus = SyncState.PENDING_DELETE
            )
            db.saleDao().upsert(deletedSale)
            enqueue(userId, "sale", saleId, "DELETE", sale.version, JSONObject().put("deleted_at", now).toString())
        }
    }

    private suspend fun recomputeMainProductTotalLocked(userId: String, productId: String, now: Long) {
        val product = db.productDao().getById(userId, productId) ?: return
        val sumQty = db.subProductDao().getActiveForProduct(userId, productId).sumOf { it.currentQty }
        val updated = product.copy(
            currentQty = sumQty,
            version = product.version + 1,
            updatedAt = now,
            syncStatus = SyncState.PENDING_UPDATE
        )
        db.productDao().upsert(updated)
        evaluateAlertLocked(updated)
        enqueue(userId, "product", updated.id, "UPDATE", product.version, productPayload(updated))
    }

    // ─── Alerts ───

    suspend fun acknowledgeAlert(userId: String, alertId: String) {
        db.stockAlertDao().acknowledge(userId, alertId)
    }

    private suspend fun evaluateAlertLocked(product: ProductEntity) {
        val now = System.currentTimeMillis()
        when (InventoryMath.evaluateHealth(product.currentQty, product.reorderLevel)) {
            StockHealth.IN_STOCK -> db.stockAlertDao().resolveForProduct(product.userId, product.id, now)
            StockHealth.LOW_STOCK -> {
                db.stockAlertDao().resolveForProduct(product.userId, product.id, now)
                db.stockAlertDao().upsert(
                    StockAlertEntity(
                        id = UUID.randomUUID().toString(),
                        userId = product.userId,
                        productId = product.id,
                        productNameSnapshot = product.name,
                        alertType = "LOW_STOCK",
                        thresholdQty = product.reorderLevel,
                        currentQty = product.currentQty,
                        status = "OPEN",
                        triggeredAt = now
                    )
                )
            }
            StockHealth.OUT_OF_STOCK -> {
                db.stockAlertDao().resolveForProduct(product.userId, product.id, now)
                db.stockAlertDao().upsert(
                    StockAlertEntity(
                        id = UUID.randomUUID().toString(),
                        userId = product.userId,
                        productId = product.id,
                        productNameSnapshot = product.name,
                        alertType = "OUT_OF_STOCK",
                        thresholdQty = product.reorderLevel,
                        currentQty = product.currentQty,
                        status = "OPEN",
                        triggeredAt = now
                    )
                )
            }
        }
    }

    // ─── Sync & Conflicts ───

    suspend fun retryFailedSync(userId: String) {
        db.syncDao().retryAllFailed(userId)
    }

    suspend fun resolveConflict(userId: String, conflict: SyncConflictEntity, choice: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (choice == "USE_SERVER") {
                val obj = runCatching { JSONObject(conflict.serverPayloadJson) }.getOrNull()
                if (obj != null) {
                    when (conflict.entityType) {
                        "product" -> {
                            val existing = db.productDao().getByIdIncludingDeleted(userId, conflict.entityId)
                            if (existing != null) {
                                db.productDao().upsert(
                                    existing.copy(
                                        name = obj.optString("name", existing.name),
                                        sellingPrice = obj.optDouble("selling_price", existing.sellingPrice),
                                        costPrice = obj.optDouble("cost_price", existing.costPrice),
                                        currentQty = obj.optDouble("current_qty", existing.currentQty),
                                        reorderLevel = obj.optDouble("reorder_level", existing.reorderLevel),
                                        notes = obj.optString("notes", existing.notes),
                                        version = conflict.serverVersion,
                                        syncStatus = SyncState.SYNCED,
                                        updatedAt = now
                                    )
                                )
                            }
                        }
                        "sub_product" -> {
                            val existing = db.subProductDao().getByIdIncludingDeleted(userId, conflict.entityId)
                            if (existing != null) {
                                db.subProductDao().upsert(
                                    existing.copy(
                                        name = obj.optString("name", existing.name),
                                        weightValue = obj.optDouble("weight_value", existing.weightValue),
                                        weightUnit = obj.optString("weight_unit", existing.weightUnit),
                                        currentQty = obj.optDouble("current_qty", existing.currentQty),
                                        oldStockQty = obj.optDouble("old_stock_qty", existing.oldStockQty),
                                        newStockQty = obj.optDouble("new_stock_qty", existing.newStockQty),
                                        version = conflict.serverVersion,
                                        syncStatus = SyncState.SYNCED,
                                        updatedAt = now
                                    )
                                )
                                recomputeMainProductTotalLocked(userId, existing.productId, now)
                            }
                        }
                        "sale" -> {
                            val existing = db.saleDao().getSaleById(userId, conflict.entityId)
                            if (existing != null) {
                                db.saleDao().upsert(
                                    existing.copy(
                                        customerName = obj.optString("customer_name", existing.customerName),
                                        subtotal = obj.optDouble("subtotal", existing.subtotal),
                                        totalAmount = obj.optDouble("total_amount", existing.totalAmount),
                                        notes = obj.optString("notes", existing.notes),
                                        version = conflict.serverVersion,
                                        syncStatus = SyncState.SYNCED,
                                        updatedAt = now
                                    )
                                )
                            }
                        }
                    }
                }
            } else if (choice == "KEEP_LOCAL") {
                enqueue(userId, conflict.entityType, conflict.entityId, "UPDATE", conflict.serverVersion, conflict.localPayloadJson)
            }
            db.syncDao().resolveConflict(userId, conflict.id, choice, now)
        }
    }

    // ─── CSV Import / Export & JSON Backup / Restore ───

    suspend fun exportProductsCsv(userId: String): String {
        val products = db.productDao().observeProducts(userId).first()
        val cats = db.categoryDao().observeCategories(userId).first().associate { it.id to it.name }
        val sups = db.supplierDao().observeSuppliers(userId).first().associate { it.id to it.name }
        return DataTransferEngine.exportProductsCsv(products, cats, sups)
    }

    suspend fun exportMovementsCsv(userId: String): String {
        return DataTransferEngine.exportMovementsCsv(db.stockMovementDao().getAllForUser(userId))
    }

    suspend fun commitImportedProducts(userId: String, products: List<ProductEntity>): Int {
        var added = 0
        db.withTransaction {
            products.forEach { p ->
                db.productDao().upsert(p)
                evaluateAlertLocked(p)
                enqueue(userId, "product", p.id, "CREATE", 0, productPayload(p))
                added++
            }
        }
        return added
    }

    suspend fun createBackupJson(userId: String): String {
        return DataTransferEngine.buildBackupJson(
            categories = db.categoryDao().getAllIncludingDeleted(userId).filter { it.deletedAt == null },
            suppliers = db.supplierDao().getAllIncludingDeleted(userId).filter { it.deletedAt == null },
            products = db.productDao().getAllIncludingDeleted(userId).filter { it.deletedAt == null },
            subProducts = db.subProductDao().getAllIncludingDeleted(userId).filter { it.deletedAt == null },
            movements = db.stockMovementDao().getAllForUser(userId),
            purchases = db.purchaseDao().getAllForUser(userId),
            sales = db.saleDao().getAllForUser(userId).filter { it.deletedAt == null },
            saleItems = db.saleDao().getAllItemsForUser(userId)
        )
    }

    suspend fun restoreBackup(userId: String, snapshot: BackupSnapshot, replaceExisting: Boolean) {
        db.withTransaction {
            if (replaceExisting) {
                db.categoryDao().clearForUser(userId)
                db.supplierDao().clearForUser(userId)
                db.subProductDao().clearForUser(userId)
                db.productDao().clearForUser(userId)
                db.stockMovementDao().clearForUser(userId)
                db.purchaseDao().clearForUser(userId)
                db.saleDao().clearForUser(userId)
                db.saleDao().clearItemsForUser(userId)
                db.stockAlertDao().clearForUser(userId)
            }
            db.categoryDao().upsertAll(snapshot.categories)
            db.supplierDao().upsertAll(snapshot.suppliers)
            db.productDao().upsertAll(snapshot.products)
            if (snapshot.subProducts.isNotEmpty()) {
                db.subProductDao().upsertAll(snapshot.subProducts)
            }
            db.stockMovementDao().insertAll(snapshot.movements)
            snapshot.purchases.forEach { db.purchaseDao().upsert(it) }
            snapshot.sales.forEach { db.saleDao().upsert(it) }
            if (snapshot.saleItems.isNotEmpty()) {
                db.saleDao().upsertItems(snapshot.saleItems)
            }
            snapshot.products.forEach { evaluateAlertLocked(it) }
        }
    }

    private suspend fun enqueue(
        userId: String, entityType: String, entityId: String,
        operation: String, baseVersion: Int, payloadJson: String
    ) {
        db.syncDao().enqueue(
            SyncQueueEntity(
                clientOpId = UUID.randomUUID().toString(),
                userId = userId,
                entityType = entityType,
                entityId = entityId,
                operation = operation,
                baseVersion = baseVersion,
                payloadJson = payloadJson
            )
        )
    }

    private suspend fun enqueueSubProduct(userId: String, sp: SubProductEntity, op: String, baseVersion: Int) {
        enqueue(
            userId, "sub_product", sp.id, op, baseVersion,
            JSONObject()
                .put("product_id", sp.productId)
                .put("name", sp.name)
                .put("weight_value", sp.weightValue)
                .put("weight_unit", sp.weightUnit)
                .put("current_qty", sp.currentQty)
                .put("old_stock_qty", sp.oldStockQty)
                .put("new_stock_qty", sp.newStockQty)
                .toString()
        )
    }

    private suspend fun enqueueSale(userId: String, sale: SaleEntity, op: String, baseVersion: Int) {
        enqueue(
            userId, "sale", sale.id, op, baseVersion,
            JSONObject()
                .put("customer_name", sale.customerName)
                .put("invoice_number", sale.invoiceNumber)
                .put("sale_date", sale.saleDate)
                .put("subtotal", sale.subtotal)
                .put("tax_amount", sale.taxAmount)
                .put("discount_amount", sale.discountAmount)
                .put("total_amount", sale.totalAmount)
                .put("payment_method", sale.paymentMethod)
                .put("payment_status", sale.paymentStatus)
                .put("notes", sale.notes)
                .put("created_at", sale.createdAt)
                .apply { if (sale.deletedAt != null) put("deleted_at", sale.deletedAt) }
                .toString()
        )
    }

    private suspend fun enqueueSaleItem(userId: String, item: SaleItemEntity, op: String, baseVersion: Int) {
        enqueue(
            userId, "sale_item", item.id, op, baseVersion,
            JSONObject()
                .put("sale_id", item.saleId)
                .put("product_id", item.productId)
                .put("product_name", item.productNameSnapshot)
                .put("sub_product_id", item.subProductId ?: JSONObject.NULL)
                .put("sub_product_name", item.subProductNameSnapshot)
                .put("weight_label", item.weightLabelSnapshot)
                .put("quantity", item.quantity)
                .put("unit_price", item.unitPrice)
                .put("unit_cost", item.unitCostSnapshot)
                .put("line_total", item.lineTotal)
                .toString()
        )
    }

    private suspend fun enqueueMovement(userId: String, mov: StockMovementEntity) {
        enqueue(
            userId, "movement", mov.id, "CREATE", 0,
            JSONObject()
                .put("product_id", mov.productId)
                .put("product_name", mov.productNameSnapshot)
                .put("sub_product_id", mov.subProductId ?: JSONObject.NULL)
                .put("sub_product_name", mov.subProductName)
                .put("weight_label", mov.weightLabel)
                .put("movement_type", mov.movementType)
                .put("qty_delta", mov.qtyDelta)
                .put("qty_before", mov.qtyBefore)
                .put("qty_after", mov.qtyAfter)
                .put("unit_cost", mov.unitCost)
                .put("reference_type", mov.referenceType ?: JSONObject.NULL)
                .put("reference_id", mov.referenceId ?: JSONObject.NULL)
                .put("note", mov.note)
                .put("client_op_id", mov.clientOpId)
                .put("created_at", mov.createdAt).toString()
        )
    }

    private fun productPayload(p: ProductEntity): String = JSONObject()
        .put("name", p.name)
        .put("category_id", p.categoryId ?: JSONObject.NULL)
        .put("supplier_id", p.supplierId ?: JSONObject.NULL)
        .put("unit", p.unit)
        .put("cost_price", p.costPrice)
        .put("selling_price", p.sellingPrice)
        .put("current_qty", p.currentQty)
        .put("reorder_level", p.reorderLevel)
        .put("notes", p.notes)
        .toString()

    private fun formatCleanQty(q: Double): String =
        if (q % 1.0 == 0.0) q.toLong().toString()
        else String.format(java.util.Locale.US, "%.2f", q).trimEnd('0').trimEnd('.')
}
