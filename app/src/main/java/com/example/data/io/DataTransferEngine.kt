package com.example.data.io

import com.example.data.local.CategoryEntity
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.SubProductEntity
import com.example.data.local.SupplierEntity
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

data class CsvImportPreview(
    val validProducts: List<ProductEntity>,
    val errors: List<String>,
    val skippedDuplicates: Int
)

data class BackupSnapshot(
    val version: Int,
    val exportedAt: Long,
    val checksum: String,
    val categories: List<CategoryEntity>,
    val suppliers: List<SupplierEntity>,
    val products: List<ProductEntity>,
    val subProducts: List<SubProductEntity> = emptyList(),
    val movements: List<StockMovementEntity>,
    val purchases: List<PurchaseEntity>,
    val sales: List<SaleEntity>,
    val saleItems: List<SaleItemEntity> = emptyList()
)

/**
 * Pure Kotlin CSV & JSON import/export engine without any SKU/barcode/QR fields.
 * - CSV formula-injection neutralization (=, +, -, @)
 * - Schema-versioned JSON backup (supports v1 & v2 restore cleanly) with SHA-256 checksum
 */
object DataTransferEngine {

    private const val BACKUP_SCHEMA_VERSION = 2

    fun sanitizeCsvCell(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in listOf('=', '+', '-', '@', '\t', '\r')) {
            "'$value"
        } else {
            value
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportProductsCsv(
        products: List<ProductEntity>,
        categoryNames: Map<String, String>,
        supplierNames: Map<String, String>
    ): String {
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for clean Excel / Telugu display
        sb.appendLine("name,category,supplier,unit,cost_price,selling_price,current_qty,reorder_level,notes")
        products.forEach { p ->
            val cat = categoryNames[p.categoryId] ?: ""
            val sup = supplierNames[p.supplierId] ?: ""
            sb.appendLine(
                listOf(
                    p.name, cat, sup, p.unit,
                    p.costPrice.toString(), p.sellingPrice.toString(),
                    p.currentQty.toString(), p.reorderLevel.toString(), p.notes
                ).joinToString(",") { sanitizeCsvCell(it) }
            )
        }
        return sb.toString()
    }

    fun exportMovementsCsv(movements: List<StockMovementEntity>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine("id,product_name,sub_product,weight,movement_type,qty_delta,qty_before,qty_after,note,created_at")
        movements.forEach { m ->
            sb.appendLine(
                listOf(
                    m.id, m.productNameSnapshot, m.subProductName, m.weightLabel, m.movementType,
                    m.qtyDelta.toString(), m.qtyBefore.toString(), m.qtyAfter.toString(),
                    m.note, m.createdAt.toString()
                ).joinToString(",") { sanitizeCsvCell(it) }
            )
        }
        return sb.toString()
    }

    fun parseProductsCsv(
        csvText: String,
        userId: String,
        existingNames: Set<String>,
        emptyFileError: String = "CSV file has no data rows.",
        missingColumnsError: (Int) -> String = { "Row $it: Missing required product name." },
        blankFieldsError: (Int) -> String = { "Row $it: Product name cannot be blank." }
    ): CsvImportPreview {
        val lines = csvText.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        if (lines.size <= 1) {
            return CsvImportPreview(emptyList(), listOf(emptyFileError), 0)
        }
        val products = mutableListOf<ProductEntity>()
        val errors = mutableListOf<String>()
        var duplicates = 0
        val seenNames = existingNames.map { it.lowercase() }.toMutableSet()

        lines.drop(1).take(5_000).forEachIndexed { idx, line ->
            val rowNum = idx + 2
            val cols = parseCsvLine(line)
            if (cols.isEmpty()) {
                errors.add(missingColumnsError(rowNum))
                return@forEachIndexed
            }
            val name = cols.getOrNull(0)?.trim().orEmpty()
            if (name.isEmpty()) {
                errors.add(blankFieldsError(rowNum))
                return@forEachIndexed
            }
            if (!seenNames.add(name.lowercase())) {
                duplicates++
                return@forEachIndexed
            }
            val unit = cols.getOrNull(3)?.trim().takeUnless { it.isNullOrEmpty() } ?: "pcs"
            val cost = cols.getOrNull(4)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val sell = cols.getOrNull(5)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val qty = cols.getOrNull(6)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val reorder = cols.getOrNull(7)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
            val notes = cols.getOrNull(8)?.trim().orEmpty()

            products.add(
                ProductEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    name = name,
                    unit = unit,
                    costPrice = cost,
                    sellingPrice = sell,
                    currentQty = qty,
                    reorderLevel = reorder,
                    notes = notes
                )
            )
        }
        return CsvImportPreview(products, errors, duplicates)
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"'); i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    out.add(cur.toString().removePrefix("'"))
                    cur.clear()
                }
                else -> cur.append(c)
            }
            i++
        }
        out.add(cur.toString().removePrefix("'"))
        return out
    }

    fun buildBackupJson(
        categories: List<CategoryEntity>,
        suppliers: List<SupplierEntity>,
        products: List<ProductEntity>,
        subProducts: List<SubProductEntity> = emptyList(),
        movements: List<StockMovementEntity>,
        purchases: List<PurchaseEntity>,
        sales: List<SaleEntity>,
        saleItems: List<SaleItemEntity> = emptyList()
    ): String {
        val data = JSONObject().apply {
            put("categories", JSONArray().apply {
                categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("name", c.name); put("colorHex", c.colorHex)
                        put("description", c.description); put("version", c.version)
                        put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
                    })
                }
            })
            put("suppliers", JSONArray().apply {
                suppliers.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("name", s.name); put("contactPerson", s.contactPerson)
                        put("phone", s.phone); put("email", s.email); put("address", s.address)
                        put("notes", s.notes); put("version", s.version)
                        put("createdAt", s.createdAt); put("updatedAt", s.updatedAt)
                    })
                }
            })
            put("products", JSONArray().apply {
                products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("categoryId", p.categoryId ?: JSONObject.NULL)
                        put("supplierId", p.supplierId ?: JSONObject.NULL)
                        put("name", p.name); put("unit", p.unit); put("costPrice", p.costPrice)
                        put("sellingPrice", p.sellingPrice); put("currentQty", p.currentQty)
                        put("reorderLevel", p.reorderLevel); put("notes", p.notes)
                        put("version", p.version); put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                    })
                }
            })
            put("subProducts", JSONArray().apply {
                subProducts.forEach { sp ->
                    put(JSONObject().apply {
                        put("id", sp.id); put("productId", sp.productId)
                        put("name", sp.name); put("weightValue", sp.weightValue)
                        put("weightUnit", sp.weightUnit); put("currentQty", sp.currentQty)
                        put("oldStockQty", sp.oldStockQty); put("newStockQty", sp.newStockQty)
                        put("version", sp.version); put("createdAt", sp.createdAt); put("updatedAt", sp.updatedAt)
                    })
                }
            })
            put("movements", JSONArray().apply {
                movements.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id); put("productId", m.productId)
                        put("productNameSnapshot", m.productNameSnapshot)
                        put("subProductId", m.subProductId ?: JSONObject.NULL)
                        put("subProductName", m.subProductName)
                        put("weightLabel", m.weightLabel)
                        put("movementType", m.movementType); put("qtyDelta", m.qtyDelta)
                        put("qtyBefore", m.qtyBefore); put("qtyAfter", m.qtyAfter)
                        put("unitCost", m.unitCost); put("note", m.note)
                        put("clientOpId", m.clientOpId); put("createdAt", m.createdAt)
                    })
                }
            })
            put("purchases", JSONArray().apply {
                purchases.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("supplierNameSnapshot", p.supplierNameSnapshot)
                        put("invoiceNumber", p.invoiceNumber); put("purchaseDate", p.purchaseDate)
                        put("subtotal", p.subtotal); put("taxAmount", p.taxAmount)
                        put("discountAmount", p.discountAmount); put("totalAmount", p.totalAmount)
                        put("paymentStatus", p.paymentStatus); put("notes", p.notes)
                    })
                }
            })
            put("sales", JSONArray().apply {
                sales.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("customerName", s.customerName)
                        put("customerPhone", s.customerPhone); put("invoiceNumber", s.invoiceNumber)
                        put("saleDate", s.saleDate); put("subtotal", s.subtotal)
                        put("taxAmount", s.taxAmount); put("discountAmount", s.discountAmount)
                        put("totalAmount", s.totalAmount); put("paymentMethod", s.paymentMethod)
                        put("paymentStatus", s.paymentStatus); put("notes", s.notes)
                    })
                }
            })
            put("saleItems", JSONArray().apply {
                saleItems.forEach { si ->
                    put(JSONObject().apply {
                        put("id", si.id); put("saleId", si.saleId); put("productId", si.productId)
                        put("productNameSnapshot", si.productNameSnapshot)
                        put("subProductId", si.subProductId ?: JSONObject.NULL)
                        put("subProductNameSnapshot", si.subProductNameSnapshot)
                        put("weightLabelSnapshot", si.weightLabelSnapshot)
                        put("quantity", si.quantity); put("unitPrice", si.unitPrice)
                        put("unitCostSnapshot", si.unitCostSnapshot); put("lineTotal", si.lineTotal)
                    })
                }
            })
        }
        val checksum = sha256(data.toString())
        return JSONObject().apply {
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("checksum", checksum)
            put("data", data)
        }.toString(2)
    }

    fun parseBackupJson(
        jsonText: String,
        targetUserId: String,
        unsupportedVersionError: (Int) -> String = { "Unsupported backup schema version: $it" },
        checksumMismatchError: String = "Backup integrity check failed (checksum mismatch)."
    ): Result<BackupSnapshot> = runCatching {
        val root = JSONObject(jsonText)
        val version = root.getInt("schemaVersion")
        require(version == 1 || version == BACKUP_SCHEMA_VERSION) { unsupportedVersionError(version) }
        val expectedChecksum = root.getString("checksum")
        val data = root.getJSONObject("data")
        val actualChecksum = sha256(data.toString())
        require(actualChecksum == expectedChecksum) { checksumMismatchError }

        val cats = data.optJSONArray("categories")?.toList { o ->
            CategoryEntity(
                id = o.getString("id"), userId = targetUserId,
                name = o.getString("name"), colorHex = o.optString("colorHex", "#E17A35"),
                description = o.optString("description", ""), version = o.optInt("version", 1),
                createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt")
            )
        }.orEmpty()

        val sups = data.optJSONArray("suppliers")?.toList { o ->
            SupplierEntity(
                id = o.getString("id"), userId = targetUserId,
                name = o.getString("name"), contactPerson = o.optString("contactPerson", ""),
                phone = o.optString("phone", ""), email = o.optString("email", ""),
                address = o.optString("address", ""), notes = o.optString("notes", ""),
                version = o.optInt("version", 1),
                createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt")
            )
        }.orEmpty()

        val prods = data.optJSONArray("products")?.toList { o ->
            ProductEntity(
                id = o.getString("id"), userId = targetUserId,
                categoryId = if (o.isNull("categoryId")) null else o.optString("categoryId"),
                supplierId = if (o.isNull("supplierId")) null else o.optString("supplierId"),
                name = o.getString("name"), unit = o.optString("unit", "pcs"),
                costPrice = o.optDouble("costPrice", 0.0), sellingPrice = o.optDouble("sellingPrice", 0.0),
                currentQty = o.optDouble("currentQty", 0.0), reorderLevel = o.optDouble("reorderLevel", 5.0),
                notes = o.optString("notes", ""), version = o.optInt("version", 1),
                createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt")
            )
        }.orEmpty()

        val subProds = data.optJSONArray("subProducts")?.toList { o ->
            SubProductEntity(
                id = o.getString("id"), userId = targetUserId,
                productId = o.getString("productId"),
                name = o.getString("name"),
                weightValue = o.optDouble("weightValue", 0.0),
                weightUnit = o.optString("weightUnit", "g"),
                currentQty = o.optDouble("currentQty", 0.0),
                oldStockQty = o.optDouble("oldStockQty", 0.0),
                newStockQty = o.optDouble("newStockQty", 0.0),
                version = o.optInt("version", 1),
                createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt")
            )
        }.orEmpty()

        val movs = data.optJSONArray("movements")?.toList { o ->
            StockMovementEntity(
                id = o.getString("id"), userId = targetUserId,
                productId = o.getString("productId"),
                productNameSnapshot = o.optString("productNameSnapshot", ""),
                subProductId = if (o.isNull("subProductId")) null else o.optString("subProductId"),
                subProductName = o.optString("subProductName", ""),
                weightLabel = o.optString("weightLabel", ""),
                movementType = o.getString("movementType"),
                qtyDelta = o.optDouble("qtyDelta", 0.0), qtyBefore = o.optDouble("qtyBefore", 0.0),
                qtyAfter = o.optDouble("qtyAfter", 0.0), unitCost = o.optDouble("unitCost", 0.0),
                note = o.optString("note", ""), clientOpId = o.optString("clientOpId", UUID.randomUUID().toString()),
                createdAt = o.optLong("createdAt")
            )
        }.orEmpty()

        val purs = data.optJSONArray("purchases")?.toList { o ->
            PurchaseEntity(
                id = o.getString("id"), userId = targetUserId,
                supplierNameSnapshot = o.optString("supplierNameSnapshot", ""),
                invoiceNumber = o.optString("invoiceNumber", ""),
                purchaseDate = o.optLong("purchaseDate"),
                subtotal = o.optDouble("subtotal", 0.0), taxAmount = o.optDouble("taxAmount", 0.0),
                discountAmount = o.optDouble("discountAmount", 0.0), totalAmount = o.optDouble("totalAmount", 0.0),
                paymentStatus = o.optString("paymentStatus", "PAID"), notes = o.optString("notes", "")
            )
        }.orEmpty()

        val sals = data.optJSONArray("sales")?.toList { o ->
            SaleEntity(
                id = o.getString("id"), userId = targetUserId,
                customerName = o.optString("customerName", ""),
                customerPhone = o.optString("customerPhone", ""),
                invoiceNumber = o.optString("invoiceNumber", ""),
                saleDate = o.optLong("saleDate"),
                subtotal = o.optDouble("subtotal", 0.0), taxAmount = o.optDouble("taxAmount", 0.0),
                discountAmount = o.optDouble("discountAmount", 0.0), totalAmount = o.optDouble("totalAmount", 0.0),
                paymentMethod = o.optString("paymentMethod", "CASH"),
                paymentStatus = o.optString("paymentStatus", "PAID"), notes = o.optString("notes", "")
            )
        }.orEmpty()

        val sItems = data.optJSONArray("saleItems")?.toList { o ->
            SaleItemEntity(
                id = o.getString("id"), userId = targetUserId,
                saleId = o.getString("saleId"), productId = o.getString("productId"),
                productNameSnapshot = o.optString("productNameSnapshot", ""),
                subProductId = if (o.isNull("subProductId")) null else o.optString("subProductId"),
                subProductNameSnapshot = o.optString("subProductNameSnapshot", ""),
                weightLabelSnapshot = o.optString("weightLabelSnapshot", ""),
                quantity = o.optDouble("quantity", 0.0), unitPrice = o.optDouble("unitPrice", 0.0),
                unitCostSnapshot = o.optDouble("unitCostSnapshot", 0.0), lineTotal = o.optDouble("lineTotal", 0.0)
            )
        }.orEmpty()

        BackupSnapshot(version, root.optLong("exportedAt"), actualChecksum, cats, sups, prods, subProds, movs, purs, sals, sItems)
    }

    private fun <T> JSONArray.toList(mapper: (JSONObject) -> T): List<T> {
        val result = mutableListOf<T>()
        for (i in 0 until length()) result.add(mapper(getJSONObject(i)))
        return result
    }

    fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
