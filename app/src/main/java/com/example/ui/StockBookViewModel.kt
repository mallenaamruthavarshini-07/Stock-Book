package com.example.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MyStockBookApp
import com.example.R
import com.example.data.io.CsvImportPreview
import com.example.data.io.DataTransferEngine
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockAlertEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.SubProductEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.UserEntity
import com.example.data.preferences.UserSettings
import com.example.data.sync.RemoteAuthResult
import com.example.data.sync.SyncOutcome
import com.example.data.sync.SyncWorker
import com.example.domain.DateSalesReport
import com.example.domain.InventoryMath
import com.example.domain.StockAnalytics
import com.example.domain.SubProductStockSummary
import com.example.ui.components.BarChartPoint
import com.example.ui.components.BiPair
import com.example.ui.components.formatQty
import com.example.ui.components.getBiMessage
import com.example.ui.components.getBiPair
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.AppThemeMode
import com.example.util.LocalizedMessageException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ProductSaleStat(
    val productId: String,
    val productName: String,
    val totalSoldQty: Double
)

data class DashboardMetrics(
    val totalStock: Double = 0.0,
    val totalSales: Double = 0.0,
    val todaySales: Double = 0.0,
    val todayNewStockAdded: Double = 0.0,
    val oldStock: Double = 0.0,
    val newStock: Double = 0.0,
    val totalOldPlusNewStock: Double = 0.0,
    val totalProducts: Int = 0,
    val totalSubProducts: Int = 0,
    val subProductSummaries: List<SubProductStockSummary> = emptyList(),
    val dailySales7d: List<BarChartPoint> = emptyList(),
    val productSales: List<ProductSaleStat> = emptyList(),
    val mostSoldProduct: ProductSaleStat? = null,
    val weeklyTrend: List<BarChartPoint> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class StockBookViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MyStockBookApp
    private val repo = app.repository
    private val prefs = app.userPreferences
    private val syncEngine = app.syncEngine

    val settings: StateFlow<UserSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val savedUsers: StateFlow<List<UserEntity>> = repo.observeUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeUser: StateFlow<UserEntity?> = combine(settings, savedUsers) { s, list ->
        list.firstOrNull { it.id == s.activeUserId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val activeUserIdFlow = combine(settings) { it[0].activeUserId }

    val products: StateFlow<List<ProductEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeProducts(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subProducts: StateFlow<List<SubProductEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeSubProducts(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val movements: StateFlow<List<StockMovementEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeMovements(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sales: StateFlow<List<SaleEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeSales(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val saleItems: StateFlow<List<SaleItemEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeAllSaleItems(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alerts: StateFlow<List<StockAlertEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeActiveAlerts(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncQueue: StateFlow<List<SyncQueueEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeSyncQueue(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingSyncCount: StateFlow<Int> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(0) else repo.observePendingCount(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val conflicts: StateFlow<List<SyncConflictEntity>> = activeUserIdFlow
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeConflicts(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subProductSummaries: StateFlow<List<SubProductStockSummary>> = combine(
        products, subProducts, movements, sales, saleItems
    ) { prods, subs, movs, sals, sItems ->
        StockAnalytics.computeSubProductSummaries(prods, subs, movs, sals, sItems)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _reportDateMillis = MutableStateFlow(StockAnalytics.startOfDayMillis(System.currentTimeMillis()))
    val reportDateMillis: StateFlow<Long> = _reportDateMillis.asStateFlow()

    fun setReportDate(millis: Long) {
        _reportDateMillis.value = StockAnalytics.startOfDayMillis(millis)
    }

    val dateReport: StateFlow<DateSalesReport> = combine(
        _reportDateMillis, sales, saleItems, movements
    ) { anchorMs, sals, sItems, movs ->
        StockAnalytics.computeDateSalesReport(anchorMs, sals, sItems, movs)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DateSalesReport(StockAnalytics.startOfDayMillis(System.currentTimeMillis()), 0.0, emptyList(), emptyList())
    )

    val metrics: StateFlow<DashboardMetrics> = combine(
        products, subProducts, movements, sales, saleItems
    ) { prods, subs, movs, sals, sItems ->
        val todayStart = StockAnalytics.startOfDayMillis(System.currentTimeMillis())
        val tomorrowStart = todayStart + DAY_MS

        val summaries = StockAnalytics.computeSubProductSummaries(prods, subs, movs, sals, sItems)
        val totalOldAdded = summaries.sumOf { it.oldStockAdded }
        val totalNewAdded = summaries.sumOf { it.newStockAdded }
        val totalOldPlusNew = summaries.sumOf { it.totalOldPlusNew }
        val totalRemainingStock = summaries.sumOf { it.remainingStock }

        val activeSaleIds = sals.filter { it.deletedAt == null }.map { it.id }.toSet()
        val salesById = sals.filter { it.deletedAt == null }.associateBy { it.id }
        val activeItems = sItems.filter { it.saleId in activeSaleIds }

        val totalSalesQty = activeItems.sumOf { it.quantity }
        val todaySalesQty = activeItems.filter { item ->
            val ts = salesById[item.saleId]?.saleDate ?: 0L
            ts in todayStart until tomorrowStart
        }.sumOf { it.quantity }
        val todayNewStockQty = movs.filter { mov ->
            mov.createdAt in todayStart until tomorrowStart &&
                mov.movementType == com.example.data.local.MovementType.NEW_STOCK &&
                mov.qtyDelta > 0.0
        }.sumOf { it.qtyDelta }

        val productSalesMap = linkedMapOf<String, Pair<String, Double>>()
        activeItems.forEach { item ->
            val prev = productSalesMap[item.productId]
            productSalesMap[item.productId] = (prev?.first ?: item.productNameSnapshot) to ((prev?.second ?: 0.0) + item.quantity)
        }
        val productSalesList = productSalesMap.entries
            .map { ProductSaleStat(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.totalSoldQty }

        val dayFmt = SimpleDateFormat("dd/MM", Locale.ENGLISH)
        val dailySales = (6 downTo 0).map { daysAgo ->
            val start = todayStart - daysAgo * DAY_MS
            val end = start + DAY_MS
            val daySold = activeItems.filter { item ->
                val ts = salesById[item.saleId]?.saleDate ?: 0L
                ts in start until end
            }.sumOf { it.quantity }
            BarChartPoint(dayFmt.format(Date(start)), inflow = 0.0, outflow = daySold)
        }

        val weeklyTrend = (6 downTo 0).map { daysAgo ->
            val start = todayStart - daysAgo * DAY_MS
            val end = start + DAY_MS
            val dayMovs = movs.filter { it.createdAt in start until end }
            val inflow = dayMovs.filter { it.qtyDelta > 0 }.sumOf { it.qtyDelta }
            val outflow = dayMovs.filter { it.qtyDelta < 0 }.sumOf { -it.qtyDelta }
            BarChartPoint(dayFmt.format(Date(start)), inflow = inflow, outflow = outflow)
        }

        DashboardMetrics(
            totalStock = totalRemainingStock,
            totalSales = totalSalesQty,
            todaySales = todaySalesQty,
            todayNewStockAdded = todayNewStockQty,
            oldStock = totalOldAdded,
            newStock = totalNewAdded,
            totalOldPlusNewStock = totalOldPlusNew,
            totalProducts = prods.size,
            totalSubProducts = subs.size,
            subProductSummaries = summaries,
            dailySales7d = dailySales,
            productSales = productSalesList,
            mostSoldProduct = productSalesList.firstOrNull(),
            weeklyTrend = weeklyTrend
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isOnline = MutableStateFlow(syncEngine.isOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _csvPreview = MutableStateFlow<CsvImportPreview?>(null)
    val csvPreview: StateFlow<CsvImportPreview?> = _csvPreview.asStateFlow()

    private val _authError = MutableStateFlow<BiPair?>(null)
    val authError: StateFlow<BiPair?> = _authError.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    fun clearAuthError() { _authError.value = null }

    fun postMessage(msg: String) { _events.tryEmit(msg) }

    private fun biMsg(@StringRes resId: Int, vararg args: Any): String =
        app.getBiMessage(resId, *args)

    private fun biPair(@StringRes resId: Int, vararg args: Any): BiPair =
        app.getBiPair(resId, *args)

    private fun formatErrorPair(t: Throwable, @StringRes fallbackRes: Int): BiPair = when (t) {
        is LocalizedMessageException -> biPair(t.resId, *t.formatArgs)
        else -> {
            val raw = t.message?.takeIf { it.isNotBlank() && !it.startsWith("localized:") }
            if (raw != null) BiPair(raw, raw) else biPair(fallbackRes)
        }
    }

    private fun formatErrorMsg(t: Throwable, @StringRes fallbackRes: Int): String =
        formatErrorPair(t, fallbackRes).combined()

    // ─── Name + Personal PIN Authentication Only ───

    fun continueWithNameAndPin(name: String, pin: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            val cleanName = name.trim()
            val cleanPin = pin.trim()
            if (cleanName.length < 2) {
                _authError.value = biPair(R.string.err_name_required)
                _authBusy.value = false
                return@launch
            }
            if (cleanPin.length < 4 || !cleanPin.all { it.isDigit() }) {
                _authError.value = biPair(R.string.err_pin_invalid)
                _authBusy.value = false
                return@launch
            }

            val serverUrl = settings.value.serverBaseUrl
            if (serverUrl.isNotBlank() && syncEngine.isOnline()) {
                when (val authRes = syncEngine.authenticateWithServer(cleanName, cleanPin, serverUrl)) {
                    is RemoteAuthResult.Success -> {
                        val linked = repo.linkOrCreateRemoteUser(
                            remoteUserId = authRes.user.id,
                            fullName = authRes.user.full_name,
                            businessName = authRes.user.business_name,
                            pin = cleanPin
                        )
                        _events.tryEmit(biMsg(R.string.msg_welcome_amma, linked.fullName))
                        _events.tryEmit(biMsg(R.string.msg_cloud_linked_syncing))
                        _authBusy.value = false
                        syncNow()
                        return@launch
                    }
                    is RemoteAuthResult.InvalidCredentials -> {
                        _authError.value = biPair(R.string.err_pin_incorrect, cleanName)
                        _authBusy.value = false
                        return@launch
                    }
                    is RemoteAuthResult.RateLimited -> {
                        _authError.value = biPair(R.string.msg_auth_rate_limited)
                        _authBusy.value = false
                        return@launch
                    }
                    is RemoteAuthResult.Unavailable -> {
                        // Server unreachable — fall back gracefully to verified offline profile.
                    }
                }
            }

            repo.continueWithNameAndPin(cleanName, cleanPin)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_welcome_amma, it.fullName))
                    if (serverUrl.isNotBlank() && syncEngine.isOnline()) syncNow()
                }
                .onFailure { _authError.value = formatErrorPair(it, R.string.msg_continue_failed) }
            _authBusy.value = false
        }
    }

    fun resetPin(name: String, newPin: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            repo.resetLocalPin(name, newPin)
                .onSuccess { _events.tryEmit(biMsg(R.string.msg_pin_reset_success, it.fullName)) }
                .onFailure { _authError.value = formatErrorPair(it, R.string.msg_continue_failed) }
            _authBusy.value = false
        }
    }

    fun switchAccount(userId: String) {
        viewModelScope.launch {
            repo.switchUser(userId)
            if (settings.value.serverBaseUrl.isNotBlank() && syncEngine.isOnline()) {
                syncNow()
            }
        }
    }

    fun logout() {
        val currentId = activeUser.value?.id
        viewModelScope.launch {
            if (currentId != null) {
                syncEngine.logoutRemote(currentId)
            }
            repo.logout()
        }
    }

    fun deleteAccount() {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            val cloudConfigured = settings.value.serverBaseUrl.isNotBlank()
            if (cloudConfigured && syncEngine.isOnline()) {
                val deletedRemotely = syncEngine.deleteRemoteAccount(uid)
                if (!deletedRemotely) {
                    _authError.value = biPair(R.string.msg_continue_failed)
                    return@launch
                }
            } else if (cloudConfigured) {
                _authError.value = biPair(R.string.msg_continue_failed)
                return@launch
            }
            repo.deleteLocalAccount(uid)
            _events.tryEmit(biMsg(R.string.msg_account_deleted))
        }
    }

    // ─── Settings Actions ───

    fun setTheme(mode: AppThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
    fun setLanguage(code: String) { if (code in setOf("te", "en", "bi")) viewModelScope.launch { prefs.setLanguage(code) } }
    fun setAmbience(mode: AmbienceMode) { viewModelScope.launch { prefs.setAmbienceMode(mode) } }
    fun setAutoSync(enabled: Boolean) { viewModelScope.launch { prefs.setAutoSync(enabled) } }

    fun saveServerUrl(url: String) {
        if (!InventoryMath.isValidServerUrl(url)) {
            _events.tryEmit(biMsg(R.string.msg_server_url_invalid))
            return
        }
        viewModelScope.launch {
            prefs.setServerUrl(url)
            _events.tryEmit(biMsg(R.string.msg_server_url_updated))
            if (url.isNotBlank() && activeUser.value != null && syncEngine.isOnline()) {
                syncNow()
            }
        }
    }

    fun testServerConnection(url: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            syncEngine.testConnection(url)
                .onSuccess { _events.tryEmit(it) }
                .onFailure { _events.tryEmit(biMsg(R.string.msg_connection_failed, it.message ?: "")) }
            _isSyncing.value = false
        }
    }

    // ─── Main Products & Subproducts (My Stocks) ───

    fun saveMainProduct(id: String?, name: String, notes: String = "", reorderLevel: Double = 5.0) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.saveMainProduct(uid, id, name, notes, reorderLevel)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_product_saved, it.name))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_save_failed)) }
        }
    }

    fun deleteMainProduct(productId: String) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.deleteMainProduct(uid, productId)
            _events.tryEmit(biMsg(R.string.msg_product_removed))
            triggerAutoSyncIfEnabled()
        }
    }

    fun addSubProduct(
        productId: String,
        subName: String,
        weightValue: Double,
        weightUnit: String,
        initialQty: Double,
        isOldStock: Boolean,
        note: String = ""
    ) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.addSubProduct(uid, productId, subName, weightValue, weightUnit, initialQty, isOldStock, note)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_subproduct_saved, it.name))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_save_failed)) }
        }
    }

    fun updateSubProductDetails(subProductId: String, subName: String, weightValue: Double, weightUnit: String) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.updateSubProductDetails(uid, subProductId, subName, weightValue, weightUnit)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_subproduct_saved, it.name))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_save_failed)) }
        }
    }

    fun deleteSubProduct(subProductId: String) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.deleteSubProduct(uid, subProductId)
            _events.tryEmit(biMsg(R.string.msg_subproduct_removed))
            triggerAutoSyncIfEnabled()
        }
    }

    fun addNewStock(
        subProductId: String,
        qtyToAdd: Double,
        note: String = "",
        weightValue: Double? = null,
        weightUnit: String? = null
    ) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.addNewStock(uid, subProductId, qtyToAdd, note, weightValue, weightUnit)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_new_stock_added, formatQty(qtyToAdd)))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_save_failed)) }
        }
    }

    fun continueWithOldStock(subProductId: String, qtyToAdd: Double, note: String = "") {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.continueWithOldStock(uid, subProductId, qtyToAdd, note)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_old_stock_continued, formatQty(it.oldStockQty)))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_save_failed)) }
        }
    }

    // ─── Sales & My Sales ───

    fun recordSubProductSale(subProductId: String, qtySold: Double, note: String = "") {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.recordSubProductSale(uid, subProductId, qtySold, note)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_sale_recorded, formatQty(qtySold)))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_sale_failed)) }
        }
    }

    fun editSaleQuantity(saleItemId: String, saleId: String, newQty: Double) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.editSaleQuantity(uid, saleItemId, saleId, newQty)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_sale_updated))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_sale_failed)) }
        }
    }

    fun cancelSale(saleId: String) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.cancelSale(uid, saleId)
                .onSuccess {
                    _events.tryEmit(biMsg(R.string.msg_sale_cancelled))
                    triggerAutoSyncIfEnabled()
                }
                .onFailure { _events.tryEmit(formatErrorMsg(it, R.string.msg_sale_failed)) }
        }
    }

    // ─── Alerts ───

    fun acknowledgeAlert(alertId: String) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch { repo.acknowledgeAlert(uid, alertId) }
    }

    // ─── Sync & Conflicts ───

    fun syncNow() {
        viewModelScope.launch {
            _isOnline.value = syncEngine.isOnline()
            _isSyncing.value = true
            when (val out = syncEngine.syncNow()) {
                is SyncOutcome.Success -> _events.tryEmit(
                    if (out.conflicts > 0) biMsg(R.string.msg_sync_success_conflicts, out.pushed, out.pulled, out.conflicts)
                    else biMsg(R.string.msg_sync_success, out.pushed, out.pulled)
                )
                is SyncOutcome.Skipped -> _events.tryEmit(out.reason)
                is SyncOutcome.Error -> _events.tryEmit(out.message)
            }
            _isSyncing.value = false
        }
    }

    fun retryFailedSync() {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            repo.retryFailedSync(uid)
            syncNow()
        }
    }

    fun resolveConflict(conflict: SyncConflictEntity, choice: String) {
        val uid = activeUser.value?.id ?: return
        val label = if (choice == "USE_SERVER") biPair(R.string.sync_use_server).en else biPair(R.string.sync_keep_local).en
        viewModelScope.launch {
            repo.resolveConflict(uid, conflict, choice)
            _events.tryEmit(biMsg(R.string.msg_conflict_resolved, label))
            syncNow()
        }
    }

    private fun triggerAutoSyncIfEnabled() {
        if (settings.value.autoSyncEnabled && settings.value.serverBaseUrl.isNotBlank()) {
            SyncWorker.enqueueNow(app)
        }
    }

    // ─── CSV & JSON Backup / Restore ───

    suspend fun generateProductsCsv(): String {
        val uid = activeUser.value?.id ?: return ""
        return repo.exportProductsCsv(uid)
    }

    suspend fun generateMovementsCsv(): String {
        val uid = activeUser.value?.id ?: return ""
        return repo.exportMovementsCsv(uid)
    }

    fun previewCsvImport(csvText: String) {
        val uid = activeUser.value?.id ?: return
        val existingNames = products.value.map { it.name.trim().lowercase() }.toSet()
        _csvPreview.value = DataTransferEngine.parseProductsCsv(
            csvText = csvText,
            userId = uid,
            existingNames = existingNames,
            emptyFileError = biMsg(R.string.csv_err_empty),
            missingColumnsError = { row -> biMsg(R.string.csv_err_missing_columns, row) },
            blankFieldsError = { row -> biMsg(R.string.csv_err_blank_fields, row) }
        )
    }

    fun clearCsvPreview() { _csvPreview.value = null }

    fun commitCsvImport() {
        val uid = activeUser.value?.id ?: return
        val preview = _csvPreview.value ?: return
        viewModelScope.launch {
            val count = repo.commitImportedProducts(uid, preview.validProducts)
            _csvPreview.value = null
            _events.tryEmit(biMsg(R.string.msg_csv_imported, count))
            triggerAutoSyncIfEnabled()
        }
    }

    suspend fun generateBackupJson(): String {
        val uid = activeUser.value?.id ?: return "{}"
        return repo.createBackupJson(uid)
    }

    fun restoreBackupJson(jsonText: String, replaceExisting: Boolean) {
        val uid = activeUser.value?.id ?: return
        viewModelScope.launch {
            DataTransferEngine.parseBackupJson(
                jsonText = jsonText,
                targetUserId = uid,
                unsupportedVersionError = { v -> biMsg(R.string.backup_err_version, v) },
                checksumMismatchError = biMsg(R.string.backup_err_checksum)
            )
                .onSuccess { snap ->
                    repo.restoreBackup(uid, snap, replaceExisting)
                    _events.tryEmit(biMsg(R.string.msg_restored_summary, snap.products.size, snap.movements.size))
                }
                .onFailure { _events.tryEmit(biMsg(R.string.msg_restore_failed, it.message ?: "")) }
        }
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000

        fun startOfDayMillis(millis: Long): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = millis
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }
    }
}
