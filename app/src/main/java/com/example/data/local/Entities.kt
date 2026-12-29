package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncState {
    const val SYNCED = "SYNCED"
    const val PENDING_CREATE = "PENDING_CREATE"
    const val PENDING_UPDATE = "PENDING_UPDATE"
    const val PENDING_DELETE = "PENDING_DELETE"
    const val CONFLICT = "CONFLICT"
}

object MovementType {
    const val IN = "IN"
    const val OUT = "OUT"
    const val ADJUST = "ADJUST"
    const val NEW_STOCK = "NEW_STOCK"
    const val OLD_STOCK = "OLD_STOCK"
    const val PURCHASE = "PURCHASE"
    const val SALE = "SALE"
    const val SALE_EDIT = "SALE_EDIT"
    const val SALE_CANCEL = "SALE_CANCEL"
    const val BULK_COUNT = "BULK_COUNT"
}

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val email: String,
    val fullName: String,
    val businessName: String,
    val passwordHash: String, // Salted PBKDF2 hash for offline PIN verification; never plaintext
    val passwordSalt: String,
    val isRemoteLinked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["userId", "name"])]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val colorHex: String = "#E17A35",
    val description: String = "",
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

@Entity(
    tableName = "suppliers",
    indices = [Index(value = ["userId", "name"])]
)
data class SupplierEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val notes: String = "",
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

/**
 * Main Product — currentQty always equals the sum of its active SubProductEntity quantities.
 * No SKU or barcode/QR fields exist anywhere in the schema.
 */
@Entity(
    tableName = "products",
    indices = [
        Index(value = ["userId", "categoryId"]),
        Index(value = ["userId", "supplierId"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val categoryId: String? = null,
    val supplierId: String? = null,
    val name: String,
    val unit: String = "pcs",
    val costPrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val currentQty: Double = 0.0,
    val reorderLevel: Double = 5.0,
    val notes: String = "",
    val isActive: Boolean = true,
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

/**
 * SubProduct variant under a Main Product, with weight (g or kg) and separate tracking
 * of Old Stock (carried-forward balance) and New Stock (freshly added balance).
 */
@Entity(
    tableName = "sub_products",
    indices = [
        Index(value = ["userId", "productId"]),
        Index(value = ["userId", "updatedAt"])
    ]
)
data class SubProductEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val productId: String,
    val name: String,
    val weightValue: Double = 0.0,
    val weightUnit: String = "g", // "g" or "kg"
    val currentQty: Double = 0.0,
    val oldStockQty: Double = 0.0,
    val newStockQty: Double = 0.0,
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    fun weightLabel(): String {
        if (weightValue <= 0.0) return ""
        val num = if (weightValue % 1.0 == 0.0) weightValue.toLong().toString()
        else String.format(java.util.Locale.US, "%.2f", weightValue).trimEnd('0').trimEnd('.')
        return "$num $weightUnit"
    }
}

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["userId", "productId", "createdAt"]),
        Index(value = ["userId", "createdAt"]),
        Index(value = ["clientOpId"], unique = true)
    ]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val productId: String,
    val productNameSnapshot: String,
    val movementType: String, // NEW_STOCK, OLD_STOCK, IN, OUT, ADJUST, PURCHASE, SALE, SALE_EDIT, SALE_CANCEL, BULK_COUNT
    val qtyDelta: Double,
    val qtyBefore: Double,
    val qtyAfter: Double,
    val unitCost: Double = 0.0,
    val referenceType: String? = null,
    val referenceId: String? = null,
    val note: String = "",
    val clientOpId: String,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val subProductId: String? = null,
    val subProductName: String = "",
    val weightLabel: String = ""
)

@Entity(
    tableName = "purchases",
    indices = [Index(value = ["userId", "purchaseDate"])]
)
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val supplierId: String? = null,
    val supplierNameSnapshot: String = "",
    val invoiceNumber: String = "",
    val purchaseDate: Long = System.currentTimeMillis(),
    val subtotal: Double = 0.0,
    val taxAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paymentStatus: String = "PAID",
    val notes: String = "",
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

@Entity(
    tableName = "purchase_items",
    indices = [Index(value = ["userId", "purchaseId"])]
)
data class PurchaseItemEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val purchaseId: String,
    val productId: String,
    val productNameSnapshot: String,
    val quantity: Double,
    val unitCost: Double,
    val lineTotal: Double
)

@Entity(
    tableName = "sales",
    indices = [Index(value = ["userId", "saleDate"])]
)
data class SaleEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val customerName: String = "",
    val customerPhone: String = "",
    val invoiceNumber: String = "",
    val saleDate: Long = System.currentTimeMillis(),
    val subtotal: Double = 0.0,
    val taxAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val paymentStatus: String = "PAID",
    val notes: String = "",
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

@Entity(
    tableName = "sale_items",
    indices = [Index(value = ["userId", "saleId"])]
)
data class SaleItemEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val saleId: String,
    val productId: String,
    val productNameSnapshot: String,
    val quantity: Double,
    val unitPrice: Double,
    val unitCostSnapshot: Double,
    val lineTotal: Double,
    val subProductId: String? = null,
    val subProductNameSnapshot: String = "",
    val weightLabelSnapshot: String = ""
)

@Entity(
    tableName = "bulk_counts",
    indices = [Index(value = ["userId", "startedAt"])]
)
data class BulkCountEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val status: String = "DRAFT",
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val notes: String = "",
    val version: Int = 1,
    val syncStatus: String = SyncState.PENDING_CREATE,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bulk_count_items",
    indices = [Index(value = ["userId", "bulkCountId"])]
)
data class BulkCountItemEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val bulkCountId: String,
    val productId: String,
    val productNameSnapshot: String,
    val expectedQty: Double,
    val countedQty: Double,
    val varianceQty: Double,
    val reason: String = "",
    val countedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_alerts",
    indices = [Index(value = ["userId", "productId", "status"])]
)
data class StockAlertEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val productId: String,
    val productNameSnapshot: String,
    val alertType: String, // LOW_STOCK, OUT_OF_STOCK
    val thresholdQty: Double,
    val currentQty: Double,
    val status: String = "OPEN", // OPEN, ACKNOWLEDGED, RESOLVED
    val triggeredAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
)

@Entity(
    tableName = "sync_queue",
    indices = [Index(value = ["userId", "status", "nextRetryAt"])]
)
data class SyncQueueEntity(
    @PrimaryKey val clientOpId: String,
    val userId: String,
    val entityType: String, // category, supplier, product, sub_product, movement, purchase, sale
    val entityId: String,
    val operation: String, // CREATE, UPDATE, DELETE
    val baseVersion: Int,
    val payloadJson: String,
    val status: String = "PENDING", // PENDING, RETRY, FAILED, CONFLICT
    val retryCount: Int = 0,
    val nextRetryAt: Long = System.currentTimeMillis(),
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_conflicts",
    indices = [Index(value = ["userId", "status"])]
)
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val entityType: String,
    val entityId: String,
    val entityTitle: String,
    val baseVersion: Int,
    val serverVersion: Int,
    val localPayloadJson: String,
    val serverPayloadJson: String,
    val status: String = "OPEN", // OPEN, RESOLVED
    val resolutionChoice: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
)
