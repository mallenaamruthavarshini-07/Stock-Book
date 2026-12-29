package com.example.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES/GCM vault for JWT access and refresh tokens.
 * Tokens are encrypted at rest per userId so credentials are never stored in plaintext.
 */
class SecureTokenVault(context: Context) {

    private val prefs = context.getSharedPreferences("mystockbook_vault", Context.MODE_PRIVATE)
    private val keyAlias = "mystockbook_jwt_master_key"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ct = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$ct"
    }

    private fun decrypt(packed: String): String? {
        return runCatching {
            val parts = packed.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    fun saveTokens(userId: String, accessToken: String, refreshToken: String) {
        runCatching {
            prefs.edit()
                .putString("acc_$userId", encrypt(accessToken))
                .putString("ref_$userId", encrypt(refreshToken))
                .apply()
        }
    }

    fun getAccessToken(userId: String): String? {
        val raw = prefs.getString("acc_$userId", null) ?: return null
        return decrypt(raw)
    }

    fun getRefreshToken(userId: String): String? {
        val raw = prefs.getString("ref_$userId", null) ?: return null
        return decrypt(raw)
    }

    fun clearTokens(userId: String) {
        prefs.edit().remove("acc_$userId").remove("ref_$userId").apply()
    }
}
