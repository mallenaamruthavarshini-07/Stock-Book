package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        CategoryEntity::class,
        SupplierEntity::class,
        ProductEntity::class,
        SubProductEntity::class,
        StockMovementEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        BulkCountEntity::class,
        BulkCountItemEntity::class,
        StockAlertEntity::class,
        SyncQueueEntity::class,
        SyncConflictEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class StockBookDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun categoryDao(): CategoryDao
    abstract fun supplierDao(): SupplierDao
    abstract fun productDao(): ProductDao
    abstract fun subProductDao(): SubProductDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun saleDao(): SaleDao
    abstract fun bulkCountDao(): BulkCountDao
    abstract fun stockAlertDao(): StockAlertDao
    abstract fun syncDao(): SyncDao

    companion object {
        /**
         * Non-destructive migration from v1 to v2:
         * - Removes sku & barcode columns from products while preserving every existing product row.
         * - Removes skuSnapshot from bulk_count_items while preserving existing rows.
         * - Creates sub_products table and seeds a carried-over Old Stock subproduct for every
         *   existing v1 product so zero stock balance is ever lost.
         * - Adds subProductId, subProductName, and weightLabel columns to stock_movements & sale_items.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Rebuild products without sku and barcode
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS products_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        categoryId TEXT,
                        supplierId TEXT,
                        name TEXT NOT NULL,
                        unit TEXT NOT NULL,
                        costPrice REAL NOT NULL,
                        sellingPrice REAL NOT NULL,
                        currentQty REAL NOT NULL,
                        reorderLevel REAL NOT NULL,
                        notes TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        version INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        deletedAt INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO products_new (
                        id, userId, categoryId, supplierId, name, unit,
                        costPrice, sellingPrice, currentQty, reorderLevel, notes,
                        isActive, version, syncStatus, createdAt, updatedAt, deletedAt
                    )
                    SELECT
                        id, userId, categoryId, supplierId, name, unit,
                        costPrice, sellingPrice, currentQty, reorderLevel, notes,
                        isActive, version, syncStatus, createdAt, updatedAt, deletedAt
                    FROM products
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE products")
                db.execSQL("ALTER TABLE products_new RENAME TO products")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_userId_categoryId ON products(userId, categoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_userId_supplierId ON products(userId, supplierId)")

                // 2. Create sub_products table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sub_products (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        productId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        weightValue REAL NOT NULL,
                        weightUnit TEXT NOT NULL,
                        currentQty REAL NOT NULL,
                        oldStockQty REAL NOT NULL,
                        newStockQty REAL NOT NULL,
                        version INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        deletedAt INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sub_products_userId_productId ON sub_products(userId, productId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sub_products_userId_updatedAt ON sub_products(userId, updatedAt)")

                // Preserve existing v1 product balances inside an Old Stock subproduct row
                db.execSQL(
                    """
                    INSERT INTO sub_products (
                        id, userId, productId, name, weightValue, weightUnit,
                        currentQty, oldStockQty, newStockQty, version, syncStatus,
                        createdAt, updatedAt, deletedAt
                    )
                    SELECT
                        id || '_default', userId, id, name, 0.0,
                        CASE WHEN LOWER(unit) IN ('kg', 'kgs') THEN 'kg' ELSE 'g' END,
                        currentQty, currentQty, 0.0, 1, syncStatus,
                        createdAt, updatedAt, deletedAt
                    FROM products
                    """.trimIndent()
                )

                // 3. Extend stock_movements with subproduct & weight metadata
                db.execSQL("ALTER TABLE stock_movements ADD COLUMN subProductId TEXT")
                db.execSQL("ALTER TABLE stock_movements ADD COLUMN subProductName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE stock_movements ADD COLUMN weightLabel TEXT NOT NULL DEFAULT ''")

                // 4. Extend sale_items with subproduct & weight metadata
                db.execSQL("ALTER TABLE sale_items ADD COLUMN subProductId TEXT")
                db.execSQL("ALTER TABLE sale_items ADD COLUMN subProductNameSnapshot TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sale_items ADD COLUMN weightLabelSnapshot TEXT NOT NULL DEFAULT ''")

                // 5. Rebuild bulk_count_items without skuSnapshot
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bulk_count_items_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        bulkCountId TEXT NOT NULL,
                        productId TEXT NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        expectedQty REAL NOT NULL,
                        countedQty REAL NOT NULL,
                        varianceQty REAL NOT NULL,
                        reason TEXT NOT NULL,
                        countedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO bulk_count_items_new (
                        id, userId, bulkCountId, productId, productNameSnapshot,
                        expectedQty, countedQty, varianceQty, reason, countedAt
                    )
                    SELECT
                        id, userId, bulkCountId, productId, productNameSnapshot,
                        expectedQty, countedQty, varianceQty, reason, countedAt
                    FROM bulk_count_items
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE bulk_count_items")
                db.execSQL("ALTER TABLE bulk_count_items_new RENAME TO bulk_count_items")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bulk_count_items_userId_bulkCountId ON bulk_count_items(userId, bulkCountId)")
            }
        }

        @Volatile
        private var INSTANCE: StockBookDatabase? = null

        fun getInstance(context: Context): StockBookDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StockBookDatabase::class.java,
                    "mystockbook.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
