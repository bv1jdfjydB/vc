package com.example.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CryptoSecurityException(message: String, cause: Throwable? = null) :
    GeneralSecurityException(message, cause)

/**
 * Hardware/OS-backed AES-256-GCM encryption manager backed exclusively by AndroidKeyStore.
 * Never embeds hardcoded key material and never falls back to plaintext on encryption or
 * decryption errors.
 */
object CryptoEncryptionManager {
    private const val TAG = "CryptoEncryption"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "izexs_local_aes_gcm_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH = 128
    private const val PREFIX = "E2EE::"

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearLastError() {
        _lastError.value = null
    }

    internal fun reportError(message: String) {
        _lastError.value = message
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply {
                load(null)
            }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                return existing
            }
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        } catch (e: Exception) {
            val msg = "تعذر تهيئة مفتاح التشفير في Android Keystore: ${e.message}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            throw CryptoSecurityException(msg, e)
        }
    }

    /**
     * Encrypts plaintext into [IV + Ciphertext] Base64 string prefixed with "E2EE::".
     * Throws [CryptoSecurityException] on any Keystore or cipher failure without plaintext fallback.
     */
    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return plainText
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
                ?: throw CryptoSecurityException("Android Keystore failed to provide GCM IV")
            if (iv.size != GCM_IV_LENGTH) {
                throw CryptoSecurityException("Unexpected GCM IV length: ${iv.size}")
            }
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
            PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: CryptoSecurityException) {
            throw e
        } catch (e: Exception) {
            val msg = "فشل التشفير المحلي عبر Android Keystore: ${e.message}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            throw CryptoSecurityException(msg, e)
        }
    }

    /**
     * Decrypts [E2EE::] AES-GCM payloads using Android Keystore.
     * Throws [CryptoSecurityException] on any integrity, key, or format error without plaintext fallback.
     */
    fun decrypt(cipherText: String): String {
        if (!cipherText.startsWith(PREFIX)) {
            return cipherText
        }
        return try {
            val key = getOrCreateKey()
            val base64Payload = cipherText.removePrefix(PREFIX)
            val combined = Base64.decode(base64Payload, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) {
                throw CryptoSecurityException("Encrypted payload is truncated or invalid")
            }

            val iv = ByteArray(GCM_IV_LENGTH)
            val rawCipher = ByteArray(combined.size - GCM_IV_LENGTH)
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
            System.arraycopy(combined, GCM_IV_LENGTH, rawCipher, 0, rawCipher.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)

            val decryptedBytes = cipher.doFinal(rawCipher)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: CryptoSecurityException) {
            throw e
        } catch (e: Exception) {
            val msg = "فشل فك التشفير المحلي — المفتاح غير مطابق أو البيانات تالفة: ${e.message}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            throw CryptoSecurityException(msg, e)
        }
    }

    fun decryptResult(cipherText: String): Result<String> {
        return runCatching { decrypt(cipherText) }
    }

    fun isEncrypted(content: String): Boolean = content.startsWith(PREFIX)
}
