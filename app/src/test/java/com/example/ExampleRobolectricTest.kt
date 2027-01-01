package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.io.DataTransferEngine
import com.example.data.local.CategoryEntity
import com.example.data.local.MovementType
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockBookDatabase
import com.example.data.local.SubProductEntity
import com.example.data.preferences.SecureTokenVault
import com.example.data.preferences.UserPreferences
import com.example.data.repository.StockBookRepository
import com.example.domain.StockAnalytics
import com.example.ui.components.getBiMessage
import com.example.ui.components.getBiPair
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: StockBookDatabase
    private lateinit var prefs: UserPreferences
    private lateinit var repo: StockBookRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, StockBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = UserPreferences(context)
        repo = StockBookRepository(
            db = db,
            prefs = prefs,
            tokenVault = SecureTokenVault(context),
            deviceIdProvider = { "test-device" }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches My Stock Book and no CAMERA permission declared`() {
        assertEquals("My Stock Book", context.getString(R.string.app_name))
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse("CAMERA permission must be completely removed", perms.contains("android.permission.CAMERA"))
    }

    @Test
    fun `stacked bilingual helper always returns Telugu first and English below`() {
        val navPair = context.getBiPair(R.string.nav_my_stocks)
        assertNotEquals(navPair.te, navPair.en)
        assertTrue(navPair.te.isNotBlank())
        assertEquals("My Stocks", navPair.en)

        val msg = context.getBiMessage(R.string.err_insufficient_stock, "2", "500 g")
        val lines = msg.split("\n")
        assertEquals(2, lines.size)
        assertNotEquals(lines[0], lines[1])
        assertTrue(lines[1].contains("2"))
    }

    @Test
    fun `subproduct new stock adds, continue old stock keeps balance, sales deduct FIFO and block negative`() = runBlocking {
        val user = repo.continueWithNameAndPin("Amma", "1234").getOrThrow()
        val prod = repo.saveMainProduct(user.id, null, "Mirchi Powder").getOrThrow()
        val sp = repo.addSubProduct(
            userId = user.id,
            productId = prod.id,
            subName = "Regular Pack",
            weightValue = 500.0,
            weightUnit = "g",
            initialQty = 10.0,
            isOldStock = true
        ).getOrThrow()

        // New Stock must add (never overwrite)
        val afterNew = repo.addNewStock(user.id, sp.id, 6.0, "Fresh batch").getOrThrow()
        assertEquals(16.0, afterNew.currentQty, 0.001)
        assertEquals(10.0, afterNew.oldStockQty, 0.001)
        assertEquals(6.0, afterNew.newStockQty, 0.001)

        // Continue Old Stock preserves balance & history
        val afterOld = repo.continueWithOldStock(user.id, sp.id, 0.0, "Carried over").getOrThrow()
        assertEquals(16.0, afterOld.currentQty, 0.001)
        assertEquals(10.0, afterOld.oldStockQty, 0.001)

        // Parent total equals sum of subproducts
        assertEquals(16.0, db.productDao().getById(user.id, prod.id)!!.currentQty, 0.001)

        // Sale deducts FIFO (old stock first)
        val sale = repo.recordSubProductSale(user.id, sp.id, 12.0).getOrThrow()
        val afterSale = db.subProductDao().getById(user.id, sp.id)!!
        assertEquals(4.0, afterSale.currentQty, 0.001)
        assertEquals(0.0, afterSale.oldStockQty, 0.001)
        assertEquals(4.0, afterSale.newStockQty, 0.001)
        assertEquals(4.0, db.productDao().getById(user.id, prod.id)!!.currentQty, 0.001)

        // Never allow negative stock
        val tooMuch = repo.recordSubProductSale(user.id, sp.id, 5.0)
        assertTrue(tooMuch.isFailure)

        // Edit sale qty down from 12 -> 7 restores 5 back to stock
        val item = db.saleDao().getItems(user.id, sale.id).first()
        repo.editSaleQuantity(user.id, item.id, sale.id, 7.0).getOrThrow()
        assertEquals(9.0, db.subProductDao().getById(user.id, sp.id)!!.currentQty, 0.001)

        // Cancel sale restores remaining 7 back to stock
        repo.cancelSale(user.id, sale.id).getOrThrow()
        assertEquals(16.0, db.subProductDao().getById(user.id, sp.id)!!.currentQty, 0.001)
        assertEquals(16.0, db.productDao().getById(user.id, prod.id)!!.currentQty, 0.001)
    }

    @Test
    fun `migration 1 to 2 preserves existing products and seeds old stock subproducts without sku or barcode`() {
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE products (
                            id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, categoryId TEXT, supplierId TEXT,
                            name TEXT NOT NULL, sku TEXT NOT NULL, barcode TEXT NOT NULL, unit TEXT NOT NULL,
                            costPrice REAL NOT NULL, sellingPrice REAL NOT NULL, currentQty REAL NOT NULL,
                            reorderLevel REAL NOT NULL, notes TEXT NOT NULL, isActive INTEGER NOT NULL,
                            version INTEGER NOT NULL, syncStatus TEXT NOT NULL, createdAt INTEGER NOT NULL,
                            updatedAt INTEGER NOT NULL, deletedAt INTEGER
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE stock_movements (
                            id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, productId TEXT NOT NULL,
                            productNameSnapshot TEXT NOT NULL, movementType TEXT NOT NULL, qtyDelta REAL NOT NULL,
                            qtyBefore REAL NOT NULL, qtyAfter REAL NOT NULL, unitCost REAL NOT NULL,
                            referenceType TEXT, referenceId TEXT, note TEXT NOT NULL, clientOpId TEXT NOT NULL,
                            syncStatus TEXT NOT NULL, createdAt INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE sale_items (
                            id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, saleId TEXT NOT NULL,
                            productId TEXT NOT NULL, productNameSnapshot TEXT NOT NULL, quantity REAL NOT NULL,
                            unitPrice REAL NOT NULL, unitCostSnapshot REAL NOT NULL, lineTotal REAL NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE bulk_count_items (
                            id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, bulkCountId TEXT NOT NULL,
                            productId TEXT NOT NULL, productNameSnapshot TEXT NOT NULL, skuSnapshot TEXT NOT NULL,
                            expectedQty REAL NOT NULL, countedQty REAL NOT NULL, varianceQty REAL NOT NULL,
                            reason TEXT NOT NULL, countedAt INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO products VALUES (
                            'p1', 'u1', NULL, NULL, 'Old TurDal', 'TD-1', '123456', 'kg',
                            80.0, 100.0, 14.0, 2.0, 'kept', 1, 1, 'SYNCED', 1000, 1000, NULL
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqlite = helper.writableDatabase
        StockBookDatabase.MIGRATION_1_2.migrate(sqlite)

        sqlite.query("PRAGMA table_info(products)").use { c ->
            val cols = mutableListOf<String>()
            while (c.moveToNext()) cols.add(c.getString(1))
            assertFalse(cols.contains("sku"))
            assertFalse(cols.contains("barcode"))
        }

        sqlite.query("SELECT name, currentQty FROM products WHERE id = 'p1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Old TurDal", c.getString(0))
            assertEquals(14.0, c.getDouble(1), 0.001)
        }

        sqlite.query("SELECT productId, currentQty, oldStockQty FROM sub_products WHERE productId = 'p1'").use { c ->
            assertTrue("Old stock subproduct must be seeded", c.moveToFirst())
            assertEquals(14.0, c.getDouble(1), 0.001)
            assertEquals(14.0, c.getDouble(2), 0.001)
        }

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `csv import works without sku column and reports bilingual error`() {
        val emptyMsg = context.getBiMessage(R.string.csv_err_empty)
        val preview = DataTransferEngine.parseProductsCsv(
            csvText = "name\n",
            userId = "u1",
            existingNames = emptySet(),
            emptyFileError = emptyMsg
        )
        assertTrue(preview.validProducts.isEmpty())
        assertEquals(listOf(emptyMsg), preview.errors)
    }

    @Test
    fun `room queries strictly isolate products and subproducts between independent users`() = runBlocking {
        db.productDao().upsert(ProductEntity(id = "p1", userId = "user_a", name = "Tea Pack", currentQty = 10.0))
        db.productDao().upsert(ProductEntity(id = "p2", userId = "user_b", name = "Coffee Jar", currentQty = 5.0))
        db.subProductDao().upsert(SubProductEntity(id = "sp1", userId = "user_a", productId = "p1", name = "250g Pack", weightValue = 250.0, weightUnit = "g", currentQty = 10.0))

        assertEquals(1, db.productDao().observeProducts("user_a").first().size)
        assertEquals(1, db.productDao().observeProducts("user_b").first().size)
        assertEquals(1, db.subProductDao().observeAllForUser("user_a").first().size)
        assertTrue(db.subProductDao().observeAllForUser("user_b").first().isEmpty())
    }

    @Test
    fun `json backup v2 includes subproducts, verifies sha256 checksum and rejects tampering`() {
        val cat = CategoryEntity(id = "c1", userId = "u1", name = "Groceries")
        val prod = ProductEntity(id = "p1", userId = "u1", categoryId = "c1", name = "Rice", currentQty = 20.0)
        val sp = SubProductEntity(id = "sp1", userId = "u1", productId = "p1", name = "Sona Masoori", weightValue = 5.0, weightUnit = "kg", currentQty = 20.0, oldStockQty = 8.0, newStockQty = 12.0)
        val json = DataTransferEngine.buildBackupJson(
            categories = listOf(cat),
            suppliers = emptyList(),
            products = listOf(prod),
            subProducts = listOf(sp),
            movements = emptyList(),
            purchases = emptyList(),
            sales = emptyList(),
            saleItems = emptyList()
        )

        val ok = DataTransferEngine.parseBackupJson(json, "u2")
        assertTrue(ok.isSuccess)
        val snap = ok.getOrThrow()
        assertEquals("u2", snap.products.first().userId)
        assertEquals(1, snap.subProducts.size)
        assertEquals("Sona Masoori", snap.subProducts.first().name)
        assertEquals(8.0, snap.subProducts.first().oldStockQty, 0.001)

        val tampered = json.replace("Rice", "Wheat")
        assertTrue(DataTransferEngine.parseBackupJson(tampered, "u2").isFailure)
    }

    @Test
    fun `santoor 100g exact formula old 50 plus new 30 equals 80 minus sold 10 equals remaining 70`() = runBlocking {
        val user = repo.continueWithNameAndPin("Amma", "1234").getOrThrow()
        val santoor = repo.saveMainProduct(user.id, null, "Santoor").getOrThrow()
        val s100 = repo.addSubProduct(
            userId = user.id,
            productId = santoor.id,
            subName = "Santoor Soap",
            weightValue = 100.0,
            weightUnit = "g",
            initialQty = 50.0,
            isOldStock = true
        ).getOrThrow()

        // Multiple New Stock additions while old stock still remains (must never overwrite)
        repo.addNewStock(user.id, s100.id, 20.0, "Batch 1").getOrThrow()
        repo.addNewStock(user.id, s100.id, 10.0, "Batch 2").getOrThrow()

        val afterAdd = db.subProductDao().getById(user.id, s100.id)!!
        assertEquals(50.0, afterAdd.oldStockQty, 0.001)
        assertEquals(30.0, afterAdd.newStockQty, 0.001)
        assertEquals(80.0, afterAdd.currentQty, 0.001)

        // Sell 10 units (FIFO deducts from old stock: 50 -> 40, new remains 30)
        val sale = repo.recordSubProductSale(user.id, s100.id, 10.0, "Customer sale").getOrThrow()

        val prods = db.productDao().observeProducts(user.id).first()
        val subs = db.subProductDao().observeAllForUser(user.id).first()
        val movs = db.stockMovementDao().observeMovements(user.id).first()
        val sales = db.saleDao().observeSales(user.id).first()
        val items = db.saleDao().observeAllSaleItems(user.id).first()

        val summary = StockAnalytics.computeSubProductSummaries(prods, subs, movs, sales, items).single()
        assertEquals(50.0, summary.oldStockAdded, 0.001)
        assertEquals(30.0, summary.newStockAdded, 0.001)
        assertEquals(80.0, summary.totalOldPlusNew, 0.001)
        assertEquals(10.0, summary.totalSold, 0.001)
        assertEquals(70.0, summary.remainingStock, 0.001)
        assertEquals(40.0, summary.remainingOldFifo, 0.001)
        assertEquals(30.0, summary.remainingNewFifo, 0.001)

        // Edit sale 10 -> 4 updates analytics & restores stock
        val item = db.saleDao().getItems(user.id, sale.id).first()
        repo.editSaleQuantity(user.id, item.id, sale.id, 4.0).getOrThrow()
        val editedSummary = StockAnalytics.computeSubProductSummaries(
            prods,
            db.subProductDao().observeAllForUser(user.id).first(),
            db.stockMovementDao().observeMovements(user.id).first(),
            db.saleDao().observeSales(user.id).first(),
            db.saleDao().observeAllSaleItems(user.id).first()
        ).single()
        assertEquals(4.0, editedSummary.totalSold, 0.001)
        assertEquals(76.0, editedSummary.remainingStock, 0.001)

        // Cancel sale restores remaining 4 -> 80 remaining, 0 sold
        repo.cancelSale(user.id, sale.id).getOrThrow()
        val cancelledMovs = db.stockMovementDao().observeMovements(user.id).first()
        val cancelledSummary = StockAnalytics.computeSubProductSummaries(
            prods,
            db.subProductDao().observeAllForUser(user.id).first(),
            cancelledMovs,
            db.saleDao().observeSales(user.id).first(),
            db.saleDao().observeAllSaleItems(user.id).first()
        ).single()
        assertEquals(0.0, cancelledSummary.totalSold, 0.001)
        assertEquals(80.0, cancelledSummary.remainingStock, 0.001)

        // Full movement history contains OLD_STOCK, NEW_STOCK, SALE, SALE_EDIT, SALE_CANCEL
        val types = cancelledMovs.map { it.movementType }.toSet()
        assertTrue(types.contains(MovementType.OLD_STOCK))
        assertTrue(types.contains(MovementType.NEW_STOCK))
        assertTrue(types.contains(MovementType.SALE))
        assertTrue(types.contains(MovementType.SALE_EDIT))
        assertTrue(types.contains(MovementType.SALE_CANCEL))
    }

    @Test
    fun `multiple products and subproducts produce exact grouped sales summary and date-wise reports`() = runBlocking {
        val user = repo.continueWithNameAndPin("Lakshmi", "5678").getOrThrow()
        val santoor = repo.saveMainProduct(user.id, null, "Santoor").getOrThrow()
        val lux = repo.saveMainProduct(user.id, null, "Lux").getOrThrow()

        val s100 = repo.addSubProduct(user.id, santoor.id, "Classic", 100.0, "g", 30.0, true).getOrThrow()
        val s200 = repo.addSubProduct(user.id, santoor.id, "Family", 200.0, "g", 25.0, true).getOrThrow()
        val l100 = repo.addSubProduct(user.id, lux.id, "Rose", 100.0, "g", 20.0, false).getOrThrow()

        // Optional weight update during addNewStock
        val updatedS100 = repo.addNewStock(user.id, s100.id, 10.0, "Updated weight", weightValue = 100.0, weightUnit = "g").getOrThrow()
        assertEquals(40.0, updatedS100.currentQty, 0.001)

        // Today's sales: Santoor 100g = 5, Santoor 200g = 8, Lux 100g = 3
        repo.recordSubProductSale(user.id, s100.id, 5.0).getOrThrow()
        repo.recordSubProductSale(user.id, s200.id, 8.0).getOrThrow()
        repo.recordSubProductSale(user.id, l100.id, 3.0).getOrThrow()

        // Insert a historical sale for yesterday directly to verify date-wise filtering
        val todayStart = StockAnalytics.startOfDayMillis(System.currentTimeMillis())
        val yesterdayMid = todayStart - StockAnalytics.DAY_MS + 3600_000L
        db.saleDao().upsert(
            SaleEntity(id = "sale_yday", userId = user.id, invoiceNumber = "INV-YDAY", totalAmount = 4.0, saleDate = yesterdayMid)
        )
        db.saleDao().upsertItems(
            listOf(
                SaleItemEntity(
                    id = "item_yday",
                    userId = user.id,
                    saleId = "sale_yday",
                    productId = santoor.id,
                    subProductId = s100.id,
                    productNameSnapshot = "Santoor",
                    subProductNameSnapshot = "Classic",
                    weightLabelSnapshot = "100 g",
                    quantity = 4.0,
                    unitPrice = 0.0,
                    unitCostSnapshot = 0.0,
                    lineTotal = 4.0
                )
            )
        )

        val sales = db.saleDao().observeSales(user.id).first()
        val items = db.saleDao().observeAllSaleItems(user.id).first()
        val movs = db.stockMovementDao().observeMovements(user.id).first()

        // Today's Report
        val todayReport = StockAnalytics.computeDateSalesReport(todayStart, sales, items, movs)
        assertEquals(16.0, todayReport.totalSoldQty, 0.001)
        assertEquals(7, todayReport.dailySeries7d.size)
        val santoorGroup = todayReport.productGroups.first { it.productId == santoor.id }
        assertEquals(13.0, santoorGroup.totalSoldQty, 0.001)
        assertEquals(8.0, santoorGroup.subProducts.first { it.subProductId == s200.id }.soldQty, 0.001)
        assertEquals(5.0, santoorGroup.subProducts.first { it.subProductId == s100.id }.soldQty, 0.001)
        assertEquals(3.0, todayReport.productGroups.first { it.productId == lux.id }.totalSoldQty, 0.001)

        // Yesterday's Report
        val ydayReport = StockAnalytics.computeDateSalesReport(yesterdayMid, sales, items, movs)
        assertEquals(4.0, ydayReport.totalSoldQty, 0.001)
        assertEquals(1, ydayReport.productGroups.size)
        assertEquals("Santoor", ydayReport.productGroups.single().productName)
        assertEquals(4.0, ydayReport.dailySeries7d.last().soldQty, 0.001)

        // Verify user B sees zero of user A's sales & movements
        val userB = repo.continueWithNameAndPin("Radha", "9999").getOrThrow()
        assertTrue(db.saleDao().observeSales(userB.id).first().isEmpty())
        assertTrue(db.saleDao().observeAllSaleItems(userB.id).first().isEmpty())
        assertTrue(db.stockMovementDao().observeMovements(userB.id).first().isEmpty())
    }

    @Test
    fun `new reports and dashboard bilingual strings are non-empty and properly paired`() {
        val keys = listOf(
            R.string.nav_reports,
            R.string.reports_title,
            R.string.reports_today_sales_title,
            R.string.reports_product_graph_title,
            R.string.reports_subproduct_graph_title,
            R.string.reports_stock_report_title,
            R.string.dash_total_products,
            R.string.dash_total_subproducts,
            R.string.dash_today_new_stock,
            R.string.dash_total_new_stock,
            R.string.dash_total_old_new,
            R.string.dash_open_reports,
            R.string.stocks_add_new_cta,
            R.string.stocks_old_plus_new,
            R.string.stocks_total_sold,
            R.string.stocks_remaining,
            R.string.sync_entity_sale,
            R.string.sync_entity_sale_item,
            R.string.msg_auth_rate_limited,
            R.string.msg_cloud_linked_syncing
        )
        keys.forEach { id ->
            val pair = context.getBiPair(id)
            assertTrue("Telugu text missing for $id", pair.te.isNotBlank())
            assertTrue("English text missing for $id", pair.en.isNotBlank())
            assertNotEquals("Untranslated key $id", pair.te, pair.en)
        }
    }

    @Test
    fun `three independent users stay strictly isolated and logout login restores exact user data`() = runBlocking {
        val amma = repo.continueWithNameAndPin("Amma", "1234").getOrThrow()
        val ammaProd = repo.saveMainProduct(amma.id, null, "Amma Turmeric").getOrThrow()
        val ammaSp = repo.addSubProduct(amma.id, ammaProd.id, "250g", 250.0, "g", 10.0, true).getOrThrow()
        repo.recordSubProductSale(amma.id, ammaSp.id, 3.0).getOrThrow()

        val lakshmi = repo.continueWithNameAndPin("Lakshmi", "5678").getOrThrow()
        val lakProd = repo.saveMainProduct(lakshmi.id, null, "Lakshmi Coffee").getOrThrow()
        repo.addSubProduct(lakshmi.id, lakProd.id, "100g", 100.0, "g", 20.0, false).getOrThrow()

        val radha = repo.continueWithNameAndPin("Radha", "9012").getOrThrow()

        // Verify strict isolation across all 3 accounts
        assertEquals(listOf("Amma Turmeric"), db.productDao().observeProducts(amma.id).first().map { it.name })
        assertEquals(listOf("Lakshmi Coffee"), db.productDao().observeProducts(lakshmi.id).first().map { it.name })
        assertTrue(db.productDao().observeProducts(radha.id).first().isEmpty())
        assertEquals(1, db.saleDao().observeSales(amma.id).first().size)
        assertTrue(db.saleDao().observeSales(lakshmi.id).first().isEmpty())
        assertTrue(db.saleDao().observeSales(radha.id).first().isEmpty())

        // Logout & re-login restores Amma's exact data
        repo.logout()
        assertEquals(null, prefs.settingsFlow.first().activeUserId)
        val restored = repo.continueWithNameAndPin("Amma", "1234").getOrThrow()
        assertEquals(amma.id, restored.id)
        assertEquals(7.0, db.subProductDao().getById(restored.id, ammaSp.id)!!.currentQty, 0.001)
        assertEquals(1, db.saleDao().observeSales(restored.id).first().size)
    }

    @Test
    fun `linkOrCreateRemoteUser migrates all local records to server UUID without data loss`() = runBlocking {
        val local = repo.continueWithNameAndPin("Amma", "1234").getOrThrow()
        val prod = repo.saveMainProduct(local.id, null, "Santoor").getOrThrow()
        val sp = repo.addSubProduct(local.id, prod.id, "100g Pack", 100.0, "g", 50.0, true).getOrThrow()
        repo.addNewStock(local.id, sp.id, 30.0).getOrThrow()
        repo.recordSubProductSale(local.id, sp.id, 10.0).getOrThrow()

        val remoteUuid = "remote-uuid-amma-001"
        val linked = repo.linkOrCreateRemoteUser(remoteUuid, "Amma", "Amma Shop", "1234")
        assertEquals(remoteUuid, linked.id)
        assertTrue(linked.isRemoteLinked)

        // Old local ID has zero leftover rows; remote UUID owns everything intact
        assertTrue(db.productDao().observeProducts(local.id).first().isEmpty())
        assertEquals(1, db.productDao().observeProducts(remoteUuid).first().size)
        assertEquals(1, db.subProductDao().observeAllForUser(remoteUuid).first().size)
        assertEquals(70.0, db.subProductDao().getById(remoteUuid, sp.id)!!.currentQty, 0.001)
        assertEquals(1, db.saleDao().observeSales(remoteUuid).first().size)
        assertEquals(1, db.saleDao().observeAllSaleItems(remoteUuid).first().size)
        assertTrue(db.stockMovementDao().observeMovements(remoteUuid).first().size >= 3)
        assertTrue(db.syncDao().getAllQueueForUser(remoteUuid).isNotEmpty())
        assertTrue(db.syncDao().getAllQueueForUser(local.id).isEmpty())
    }

    @Test
    fun `sale record edit cancel and product delete enqueue complete sync operations`() = runBlocking {
        val user = repo.continueWithNameAndPin("Amma", "1234").getOrThrow()
        val prod = repo.saveMainProduct(user.id, null, "Soap").getOrThrow()
        val sp = repo.addSubProduct(user.id, prod.id, "100g", 100.0, "g", 20.0, true).getOrThrow()
        val sale = repo.recordSubProductSale(user.id, sp.id, 5.0).getOrThrow()
        val item = db.saleDao().getItems(user.id, sale.id).first()

        val queueAfterSale = db.syncDao().getAllQueueForUser(user.id)
        assertTrue(queueAfterSale.any { it.entityType == "sale" && it.entityId == sale.id && it.operation == "CREATE" })
        assertTrue(queueAfterSale.any { it.entityType == "sale_item" && it.entityId == item.id && it.operation == "CREATE" })

        repo.editSaleQuantity(user.id, item.id, sale.id, 3.0).getOrThrow()
        val queueAfterEdit = db.syncDao().getAllQueueForUser(user.id)
        assertTrue(queueAfterEdit.any { it.entityType == "sale" && it.entityId == sale.id && it.operation == "UPDATE" })
        assertTrue(queueAfterEdit.any { it.entityType == "sale_item" && it.entityId == item.id && it.operation == "UPDATE" })

        repo.cancelSale(user.id, sale.id).getOrThrow()
        val queueAfterCancel = db.syncDao().getAllQueueForUser(user.id)
        assertTrue(queueAfterCancel.any { it.entityType == "sale" && it.entityId == sale.id && it.operation == "DELETE" })

        repo.deleteMainProduct(user.id, prod.id)
        val queueAfterDelete = db.syncDao().getAllQueueForUser(user.id)
        assertTrue(queueAfterDelete.any { it.entityType == "sub_product" && it.entityId == sp.id && it.operation == "DELETE" })
        assertTrue(queueAfterDelete.any { it.entityType == "product" && it.entityId == prod.id && it.operation == "DELETE" })
    }

    @Test
    fun `user preferences isolate sync cursors per account`() = runBlocking {
        prefs.updateSyncCursor("user-1", 1000L, "1700000000001")
        prefs.updateSyncCursor("user-2", 2000L, "1700000000999")

        assertEquals("1700000000001", prefs.getSyncCursor("user-1"))
        assertEquals("1700000000999", prefs.getSyncCursor("user-2"))
        assertEquals("0", prefs.getSyncCursor("user-3"))

        prefs.clearSyncCursor("user-1")
        assertEquals("0", prefs.getSyncCursor("user-1"))
        assertEquals("1700000000999", prefs.getSyncCursor("user-2"))
    }
}

