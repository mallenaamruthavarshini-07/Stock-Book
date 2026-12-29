package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY updatedAt DESC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserEntity)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteById(userId: String)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE userId = :userId AND deletedAt IS NULL ORDER BY name ASC")
    fun observeCategories(userId: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE userId = :userId")
    suspend fun getAllIncludingDeleted(userId: String): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getById(userId: String, id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CategoryEntity>)

    @Query("UPDATE categories SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM categories WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers WHERE userId = :userId AND deletedAt IS NULL ORDER BY name ASC")
    fun observeSuppliers(userId: String): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE userId = :userId")
    suspend fun getAllIncludingDeleted(userId: String): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getById(userId: String, id: String): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SupplierEntity>)

    @Query("UPDATE suppliers SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM suppliers WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE userId = :userId AND deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeProducts(userId: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE userId = :userId")
    suspend fun getAllIncludingDeleted(userId: String): List<ProductEntity>

    @Query("SELECT * FROM products WHERE userId = :userId AND id = :id AND deletedAt IS NULL LIMIT 1")
    suspend fun getById(userId: String, id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getByIdIncludingDeleted(userId: String, id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE userId = :userId AND deletedAt IS NULL AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByName(userId: String, name: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ProductEntity>)

    @Query("UPDATE products SET currentQty = :newQty, version = version + 1, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE userId = :userId AND id = :productId")
    suspend fun updateStock(userId: String, productId: String, newQty: Double, updatedAt: Long, syncStatus: String)

    @Query("UPDATE products SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM products WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface SubProductDao {
    @Query("SELECT * FROM sub_products WHERE userId = :userId AND deletedAt IS NULL ORDER BY createdAt ASC")
    fun observeAllForUser(userId: String): Flow<List<SubProductEntity>>

    @Query("SELECT * FROM sub_products WHERE userId = :userId AND productId = :productId AND deletedAt IS NULL ORDER BY createdAt ASC")
    fun observeForProduct(userId: String, productId: String): Flow<List<SubProductEntity>>

    @Query("SELECT * FROM sub_products WHERE userId = :userId AND productId = :productId AND deletedAt IS NULL")
    suspend fun getActiveForProduct(userId: String, productId: String): List<SubProductEntity>

    @Query("SELECT * FROM sub_products WHERE userId = :userId AND id = :id AND deletedAt IS NULL LIMIT 1")
    suspend fun getById(userId: String, id: String): SubProductEntity?

    @Query("SELECT * FROM sub_products WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getByIdIncludingDeleted(userId: String, id: String): SubProductEntity?

    @Query("SELECT * FROM sub_products WHERE userId = :userId")
    suspend fun getAllIncludingDeleted(userId: String): List<SubProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SubProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SubProductEntity>)

    @Query("UPDATE sub_products SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM sub_products WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface StockMovementDao {
    @Query("SELECT * FROM stock_movements WHERE userId = :userId ORDER BY createdAt DESC LIMIT 1000")
    fun observeMovements(userId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE userId = :userId AND productId = :productId ORDER BY createdAt DESC")
    fun observeMovementsForProduct(userId: String, productId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE userId = :userId AND subProductId = :subProductId ORDER BY createdAt DESC")
    fun observeMovementsForSubProduct(userId: String, subProductId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE userId = :userId ORDER BY createdAt DESC")
    suspend fun getAllForUser(userId: String): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: StockMovementEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entities: List<StockMovementEntity>)

    @Query("UPDATE stock_movements SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM stock_movements WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface PurchaseDao {
    @Query("SELECT * FROM purchases WHERE userId = :userId AND deletedAt IS NULL ORDER BY purchaseDate DESC")
    fun observePurchases(userId: String): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchase_items WHERE userId = :userId AND purchaseId = :purchaseId")
    suspend fun getItems(userId: String, purchaseId: String): List<PurchaseItemEntity>

    @Query("SELECT * FROM purchases WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<PurchaseEntity>

    @Query("SELECT * FROM purchase_items WHERE userId = :userId")
    suspend fun getAllItemsForUser(userId: String): List<PurchaseItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PurchaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<PurchaseItemEntity>)

    @Query("UPDATE purchases SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("UPDATE purchase_items SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignItemsUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM purchases WHERE userId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("DELETE FROM purchase_items WHERE userId = :userId")
    suspend fun clearItemsForUser(userId: String)
}

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales WHERE userId = :userId AND deletedAt IS NULL ORDER BY saleDate DESC")
    fun observeSales(userId: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sale_items WHERE userId = :userId")
    fun observeAllSaleItems(userId: String): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sales WHERE userId = :userId AND id = :saleId LIMIT 1")
    suspend fun getSaleById(userId: String, saleId: String): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE userId = :userId AND saleId = :saleId")
    suspend fun getItems(userId: String, saleId: String): List<SaleItemEntity>

    @Query("SELECT * FROM sale_items WHERE userId = :userId AND id = :itemId LIMIT 1")
    suspend fun getItemById(userId: String, itemId: String): SaleItemEntity?

    @Query("SELECT * FROM sales WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<SaleEntity>

    @Query("SELECT * FROM sale_items WHERE userId = :userId")
    suspend fun getAllItemsForUser(userId: String): List<SaleItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<SaleItemEntity>)

    @Query("DELETE FROM sale_items WHERE userId = :userId AND saleId = :saleId")
    suspend fun deleteItemsForSale(userId: String, saleId: String)

    @Query("UPDATE sales SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("UPDATE sale_items SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignItemsUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM sales WHERE userId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("DELETE FROM sale_items WHERE userId = :userId")
    suspend fun clearItemsForUser(userId: String)
}

@Dao
interface BulkCountDao {
    @Query("SELECT * FROM bulk_counts WHERE userId = :userId ORDER BY startedAt DESC")
    fun observeSessions(userId: String): Flow<List<BulkCountEntity>>

    @Query("SELECT * FROM bulk_count_items WHERE userId = :userId AND bulkCountId = :sessionId ORDER BY productNameSnapshot ASC")
    fun observeItems(userId: String, sessionId: String): Flow<List<BulkCountItemEntity>>

    @Query("SELECT * FROM bulk_count_items WHERE userId = :userId AND bulkCountId = :sessionId")
    suspend fun getItems(userId: String, sessionId: String): List<BulkCountItemEntity>

    @Query("SELECT * FROM bulk_counts WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getSession(userId: String, id: String): BulkCountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(entity: BulkCountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<BulkCountItemEntity>)

    @Update
    suspend fun updateItem(item: BulkCountItemEntity)

    @Query("UPDATE bulk_counts SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("UPDATE bulk_count_items SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignItemsUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM bulk_counts WHERE userId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("DELETE FROM bulk_count_items WHERE userId = :userId")
    suspend fun clearItemsForUser(userId: String)
}

@Dao
interface StockAlertDao {
    @Query("SELECT * FROM stock_alerts WHERE userId = :userId AND status != 'RESOLVED' ORDER BY triggeredAt DESC")
    fun observeActiveAlerts(userId: String): Flow<List<StockAlertEntity>>

    @Query("SELECT * FROM stock_alerts WHERE userId = :userId AND productId = :productId AND status != 'RESOLVED'")
    suspend fun getOpenForProduct(userId: String, productId: String): List<StockAlertEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StockAlertEntity)

    @Query("UPDATE stock_alerts SET status = 'ACKNOWLEDGED' WHERE userId = :userId AND id = :alertId")
    suspend fun acknowledge(userId: String, alertId: String)

    @Query("UPDATE stock_alerts SET status = 'RESOLVED', resolvedAt = :resolvedAt WHERE userId = :userId AND productId = :productId AND status != 'RESOLVED'")
    suspend fun resolveForProduct(userId: String, productId: String, resolvedAt: Long)

    @Query("UPDATE stock_alerts SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM stock_alerts WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_queue WHERE userId = :userId ORDER BY createdAt ASC")
    fun observeQueue(userId: String): Flow<List<SyncQueueEntity>>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE userId = :userId AND status IN ('PENDING', 'RETRY', 'FAILED')")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT * FROM sync_queue WHERE userId = :userId AND status IN ('PENDING', 'RETRY') AND nextRetryAt <= :now ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getReadyOps(userId: String, now: Long, limit: Int = 50): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(op: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE userId = :userId AND clientOpId = :clientOpId")
    suspend fun removeOp(userId: String, clientOpId: String)

    @Query("UPDATE sync_queue SET status = :status, retryCount = :retryCount, nextRetryAt = :nextRetryAt, lastError = :lastError WHERE userId = :userId AND clientOpId = :clientOpId")
    suspend fun updateOpState(userId: String, clientOpId: String, status: String, retryCount: Int, nextRetryAt: Long, lastError: String?)

    @Query("UPDATE sync_queue SET status = 'PENDING', nextRetryAt = 0 WHERE userId = :userId AND status IN ('RETRY', 'FAILED')")
    suspend fun retryAllFailed(userId: String)

    @Query("SELECT * FROM sync_conflicts WHERE userId = :userId AND status = 'OPEN' ORDER BY createdAt DESC")
    fun observeOpenConflicts(userId: String): Flow<List<SyncConflictEntity>>

    @Query("SELECT COUNT(*) FROM sync_conflicts WHERE userId = :userId AND status = 'OPEN'")
    fun observeOpenConflictCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: SyncConflictEntity)

    @Query("UPDATE sync_conflicts SET status = 'RESOLVED', resolutionChoice = :choice, resolvedAt = :resolvedAt WHERE userId = :userId AND id = :conflictId")
    suspend fun resolveConflict(userId: String, conflictId: String, choice: String, resolvedAt: Long)

    @Query("SELECT * FROM sync_queue WHERE userId = :userId")
    suspend fun getAllQueueForUser(userId: String): List<SyncQueueEntity>

    @Query("UPDATE sync_queue SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignQueueUserId(oldUserId: String, newUserId: String)

    @Query("UPDATE sync_conflicts SET userId = :newUserId WHERE userId = :oldUserId")
    suspend fun reassignConflictsUserId(oldUserId: String, newUserId: String)

    @Query("DELETE FROM sync_queue WHERE userId = :userId")
    suspend fun clearQueueForUser(userId: String)

    @Query("DELETE FROM sync_conflicts WHERE userId = :userId")
    suspend fun clearConflictsForUser(userId: String)
}
