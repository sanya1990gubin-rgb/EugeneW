package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive local data (history, bookmarks, saved tabs, per-site rules)
 * with an AES-256-GCM key stored inside Android Keystore.
 *
 * Values are encoded as `enc:v1:<base64(iv + ciphertext + tag)>`.
 * Unprefixed plaintext values are passed through transparently on read to allow
 * seamless migration from older app versions without data loss.
 */
object KeystoreVault {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "eugenew_browser_vault_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val PREFIX = "enc:v1:"

    @Volatile
    private var testKeyOverride: SecretKey? = null

    @Volatile
    private var cachedKey: SecretKey? = null

    private val keyLock = Any()

    /** Visible for JVM unit tests where AndroidKeyStore is unavailable. */
    internal fun setTestKeyForTesting(key: SecretKey?) {
        testKeyOverride = key
        cachedKey = null
    }

    private fun getOrCreateKey(): SecretKey? {
        testKeyOverride?.let { return it }
        cachedKey?.let { return it }
        return synchronized(keyLock) {
            cachedKey?.let { return@synchronized it }
            try {
                val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) {
                    cachedKey = existing
                    return@synchronized existing
                }
                val generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    KEYSTORE_PROVIDER,
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                generator.init(spec)
                val created = generator.generateKey()
                cachedKey = created
                created
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun isKeystoreAvailable(): Boolean = getOrCreateKey() != null

    /**
     * Encrypts [plaintext]. If Keystore is temporarily unavailable (e.g. direct-boot
     * or stripped JVM test runtime), returns [plaintext] only if encryption cannot run
     * so we never crash or silently corrupt data.
     */
    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty() || isEncrypted(plaintext)) return plaintext
        val key = getOrCreateKey() ?: return plaintext
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            PREFIX + encoded
        } catch (_: Throwable) {
            plaintext
        }
    }

    /**
     * Decrypts a value encrypted with [encrypt]. Plaintext values without the prefix
     * are returned as-is for migration compatibility. If decryption fails (for example,
     * after a keystore reset), returns an empty string instead of leaking raw bytes.
     */
    fun decrypt(stored: String): String {
        if (stored.isEmpty() || !isEncrypted(stored)) return stored
        val key = getOrCreateKey() ?: return ""
        return try {
            val encoded = stored.removePrefix(PREFIX)
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH_BYTES) return ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH_BYTES)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }
}
