package com.example.domain

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.min
import kotlin.math.pow

object PasswordHasher {
    private const val ITERATIONS = 12_000
    private const val KEY_LENGTH = 256

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    fun hashPassword(password: String, saltBase64: String): String {
        val salt = android.util.Base64.decode(saltBase64, android.util.Base64.NO_WRAP)
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
    }

    fun verify(password: String, saltBase64: String, expectedHash: String): Boolean {
        val actual = hashPassword(password, saltBase64)
        return constantTimeEquals(actual, expectedHash)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }
}

enum class StockHealth { IN_STOCK, LOW_STOCK, OUT_OF_STOCK }

object InventoryMath {
    fun evaluateHealth(currentQty: Double, reorderLevel: Double): StockHealth = when {
        currentQty <= 0.0 -> StockHealth.OUT_OF_STOCK
        currentQty <= reorderLevel -> StockHealth.LOW_STOCK
        else -> StockHealth.IN_STOCK
    }

    fun computeLineTotal(quantity: Double, unitPrice: Double): Double =
        (quantity.coerceAtLeast(0.0) * unitPrice.coerceAtLeast(0.0))

    fun computeInvoiceTotal(subtotal: Double, taxAmount: Double, discountAmount: Double): Double =
        (subtotal + taxAmount.coerceAtLeast(0.0) - discountAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)

    /**
     * Exponential backoff for sync retry: 15s -> 30s -> 60s -> 120s -> ... capped at 1 hour.
     */
    fun nextBackoffMillis(retryCount: Int): Long {
        val baseMs = 15_000L
        val maxMs = 3_600_000L
        val factor = 2.0.pow(retryCount.coerceAtLeast(0).toDouble()).toLong()
        return min(maxMs, baseMs * factor)
    }

    fun isValidEmail(email: String): Boolean =
        email.trim().matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))

    fun isValidServerUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return true // empty means offline-only mode
        return trimmed.startsWith("https://") ||
            trimmed.startsWith("http://10.0.2.2") ||
            trimmed.startsWith("http://127.0.0.1") ||
            trimmed.startsWith("http://localhost")
    }
}
