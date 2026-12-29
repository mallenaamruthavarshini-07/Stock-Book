package com.example

import com.example.data.io.DataTransferEngine
import com.example.data.local.CategoryEntity
import com.example.data.local.ProductEntity
import com.example.domain.InventoryMath
import com.example.domain.StockHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryMathTest {

    @Test
    fun `evaluateHealth classifies in low and out of stock accurately`() {
        assertEquals(StockHealth.OUT_OF_STOCK, InventoryMath.evaluateHealth(0.0, 5.0))
        assertEquals(StockHealth.LOW_STOCK, InventoryMath.evaluateHealth(5.0, 5.0))
        assertEquals(StockHealth.LOW_STOCK, InventoryMath.evaluateHealth(2.0, 5.0))
        assertEquals(StockHealth.IN_STOCK, InventoryMath.evaluateHealth(12.0, 5.0))
    }

    @Test
    fun `invoice totals handle tax and discount safely`() {
        val line = InventoryMath.computeLineTotal(3.0, 100.0)
        assertEquals(300.0, line, 0.001)
        assertEquals(320.0, InventoryMath.computeInvoiceTotal(300.0, 40.0, 20.0), 0.001)
        assertEquals(0.0, InventoryMath.computeInvoiceTotal(50.0, 0.0, 100.0), 0.001)
    }

    @Test
    fun `backoff doubles and caps at one hour`() {
        assertEquals(15_000L, InventoryMath.nextBackoffMillis(0))
        assertEquals(30_000L, InventoryMath.nextBackoffMillis(1))
        assertEquals(60_000L, InventoryMath.nextBackoffMillis(2))
        assertEquals(3_600_000L, InventoryMath.nextBackoffMillis(20))
    }

    @Test
    fun `server url validation enforces https except localhost`() {
        assertTrue(InventoryMath.isValidServerUrl(""))
        assertTrue(InventoryMath.isValidServerUrl("https://api.mystockbook.com"))
        assertTrue(InventoryMath.isValidServerUrl("http://10.0.2.2:8000"))
        assertFalse(InventoryMath.isValidServerUrl("http://insecure.example.com"))
    }

    @Test
    fun `csv export neutralizes formula injection and parses cleanly`() {
        val p = ProductEntity(
            id = "p1", userId = "u1", name = "=SUM(A1:A2)",
            unit = "pcs", costPrice = 10.0, sellingPrice = 15.0, currentQty = 8.0
        )
        val csv = DataTransferEngine.exportProductsCsv(listOf(p), emptyMap(), emptyMap())
        assertTrue(csv.contains("\"'=SUM(A1:A2)\""))

        val preview = DataTransferEngine.parseProductsCsv(csv, "u1", emptySet())
        assertEquals(1, preview.validProducts.size)
        assertEquals(0, preview.errors.size)
    }
}
