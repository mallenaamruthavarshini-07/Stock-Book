package com.example.domain

import com.example.data.local.MovementType
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.SubProductEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SubProductStockSummary(
    val subProductId: String,
    val productId: String,
    val productName: String,
    val subProductName: String,
    val weightLabel: String,
    val oldStockAdded: Double,
    val newStockAdded: Double,
    val totalOldPlusNew: Double,
    val totalSold: Double,
    val remainingStock: Double,
    val remainingOldFifo: Double,
    val remainingNewFifo: Double
)

data class SubProductSaleReportEntry(
    val subProductId: String,
    val subProductName: String,
    val weightLabel: String,
    val soldQty: Double
)

data class ProductSaleReportGroup(
    val productId: String,
    val productName: String,
    val totalSoldQty: Double,
    val subProducts: List<SubProductSaleReportEntry>
)

data class DailyPoint(
    val label: String,
    val soldQty: Double,
    val newStockQty: Double
)

data class DateSalesReport(
    val dateMillis: Long,
    val totalSoldQty: Double,
    val productGroups: List<ProductSaleReportGroup>,
    val dailySeries7d: List<DailyPoint>
)

/**
 * Pure analytics engine computing exact cumulative stock & sales metrics from live DB rows.
 *
 * Guarantees:
 *   Total Stock     = Old Stock + New Stock
 *   Remaining Stock = Old Stock + New Stock - Total Sold Quantity
 */
object StockAnalytics {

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

    fun computeSubProductSummaries(
        products: List<ProductEntity>,
        subProducts: List<SubProductEntity>,
        movements: List<StockMovementEntity>,
        sales: List<SaleEntity>,
        saleItems: List<SaleItemEntity>
    ): List<SubProductStockSummary> {
        val productsById = products.associateBy { it.id }
        val activeSaleIds = sales.filter { it.deletedAt == null }.map { it.id }.toSet()
        val soldBySub = saleItems
            .filter { it.saleId in activeSaleIds && it.subProductId != null }
            .groupBy { it.subProductId!! }
            .mapValues { (_, list) -> list.sumOf { it.quantity } }

        val movsBySub = movements
            .filter { it.subProductId != null }
            .groupBy { it.subProductId!! }

        return subProducts.map { sp ->
            val parentName = productsById[sp.productId]?.name ?: ""
            val subMovs = movsBySub[sp.id].orEmpty()
            val soldQty = soldBySub[sp.id] ?: 0.0

            val recordedOldAdded = subMovs
                .filter { it.movementType == MovementType.OLD_STOCK && it.qtyDelta > 0.0 }
                .sumOf { it.qtyDelta }
            val recordedNewAdded = subMovs
                .filter { (it.movementType == MovementType.NEW_STOCK || it.movementType == MovementType.IN) && it.qtyDelta > 0.0 }
                .sumOf { it.qtyDelta }

            val (oldAdded, newAdded) = if (recordedOldAdded + recordedNewAdded > 0.0) {
                recordedOldAdded to recordedNewAdded
            } else {
                // Fallback for rows restored/migrated without movement history
                val inferredOld = sp.oldStockQty + soldQty
                val inferredNew = sp.newStockQty
                inferredOld to inferredNew
            }

            val totalOldPlusNew = oldAdded + newAdded
            val remaining = (totalOldPlusNew - soldQty).coerceAtLeast(0.0)

            SubProductStockSummary(
                subProductId = sp.id,
                productId = sp.productId,
                productName = parentName,
                subProductName = sp.name,
                weightLabel = sp.weightLabel(),
                oldStockAdded = oldAdded,
                newStockAdded = newAdded,
                totalOldPlusNew = totalOldPlusNew,
                totalSold = soldQty,
                remainingStock = remaining,
                remainingOldFifo = sp.oldStockQty,
                remainingNewFifo = sp.newStockQty
            )
        }.sortedWith(compareBy({ it.productName.lowercase() }, { it.subProductName.lowercase() }))
    }

    fun computeDateSalesReport(
        anchorDateMillis: Long,
        sales: List<SaleEntity>,
        saleItems: List<SaleItemEntity>,
        movements: List<StockMovementEntity>
    ): DateSalesReport {
        val dayStart = startOfDayMillis(anchorDateMillis)
        val dayEnd = dayStart + DAY_MS

        val activeSalesById = sales.filter { it.deletedAt == null }.associateBy { it.id }
        val activeItems = saleItems.filter { it.saleId in activeSalesById }

        val itemsOnDate = activeItems.filter { item ->
            val ts = activeSalesById[item.saleId]?.saleDate ?: 0L
            ts in dayStart until dayEnd
        }

        val groups = groupSaleItemsByProductAndSub(itemsOnDate)
        val totalSold = itemsOnDate.sumOf { it.quantity }

        val fmt = SimpleDateFormat("dd/MM", Locale.ENGLISH)
        val dailySeries = (6 downTo 0).map { daysAgo ->
            val start = dayStart - daysAgo * DAY_MS
            val end = start + DAY_MS
            val daySold = activeItems.filter { item ->
                val ts = activeSalesById[item.saleId]?.saleDate ?: 0L
                ts in start until end
            }.sumOf { it.quantity }
            val dayNewStock = movements.filter { mov ->
                mov.createdAt in start until end &&
                    mov.movementType == MovementType.NEW_STOCK &&
                    mov.qtyDelta > 0.0
            }.sumOf { it.qtyDelta }
            DailyPoint(label = fmt.format(Date(start)), soldQty = daySold, newStockQty = dayNewStock)
        }

        return DateSalesReport(
            dateMillis = dayStart,
            totalSoldQty = totalSold,
            productGroups = groups,
            dailySeries7d = dailySeries
        )
    }

    fun groupSaleItemsByProductAndSub(items: List<SaleItemEntity>): List<ProductSaleReportGroup> {
        return items.groupBy { it.productId }
            .map { (productId, prodItems) ->
                val productName = prodItems.first().productNameSnapshot
                val subGroups = prodItems.groupBy {
                    it.subProductId ?: "${it.subProductNameSnapshot}|${it.weightLabelSnapshot}"
                }.map { (key, sItems) ->
                    val first = sItems.first()
                    SubProductSaleReportEntry(
                        subProductId = first.subProductId ?: key,
                        subProductName = first.subProductNameSnapshot.ifBlank { productName },
                        weightLabel = first.weightLabelSnapshot,
                        soldQty = sItems.sumOf { it.quantity }
                    )
                }.sortedByDescending { it.soldQty }

                ProductSaleReportGroup(
                    productId = productId,
                    productName = productName,
                    totalSoldQty = prodItems.sumOf { it.quantity },
                    subProducts = subGroups
                )
            }
            .sortedByDescending { it.totalSoldQty }
    }
}
