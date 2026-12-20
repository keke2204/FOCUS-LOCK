package com.focuslock.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class KeystoreHealthStatus(
    val keystoreAvailable: Boolean,
    val keyAliasPresent: Boolean,
    val detail: String
)

interface TextEncryptor {
    fun checkHealth(): KeystoreHealthStatus
    fun encrypt(plaintext: String): Result<String>
    fun decrypt(encoded: String): Result<String>
    fun clearKey(): Result<Unit>
}

/**
 * Provides hardware-backed (where available) AES-256-GCM encryption via AndroidKeyStore
 * for sensitive local security state such as recovery timestamps and passcode hashes.
 */
class KeystoreCryptoManager : TextEncryptor {

    override fun checkHealth(): KeystoreHealthStatus {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val hasAlias = keyStore.containsAlias(KEY_ALIAS)
            KeystoreHealthStatus(
                keystoreAvailable = true,
                keyAliasPresent = hasAlias,
                detail = if (hasAlias) {
                    "Android Keystore AES-256-GCM key active."
                } else {
                    "Android Keystore available; master key will be provisioned on first sensitive write."
                }
            )
        }.getOrElse { error ->
            KeystoreHealthStatus(
                keystoreAvailable = false,
                keyAliasPresent = false,
                detail = "Android Keystore unavailable: ${error.javaClass.simpleName}"
            )
        }
    }

    override fun encrypt(plaintext: String): Result<String> = runCatching {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(encoded: String): Result<String> = runCatching {
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        require(raw.size > 13) { "Malformed encrypted payload" }
        val ivSize = raw[0].toInt() and 0xFF
        require(ivSize in 12..16 && raw.size > 1 + ivSize) { "Invalid GCM IV length" }
        val iv = raw.copyOfRange(1, 1 + ivSize)
        val ciphertext = raw.copyOfRange(1 + ivSize, raw.size)
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(ciphertext)
        String(plain, StandardCharsets.UTF_8)
    }

    override fun clearKey(): Result<Unit> = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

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
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "focus_lock_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

class SecureRecoveryStore(
    private val context: Context,
    private val crypto: TextEncryptor = KeystoreCryptoManager()
) {
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun saveRecoveryCooldownUntil(packageName: String, untilEpochMs: Long): Boolean {
        val encrypted = crypto.encrypt(untilEpochMs.toString()).getOrNull() ?: return false
        prefs.edit().putString("cooldown_$packageName", encrypted).apply()
        return true
    }

    fun getRecoveryCooldownUntil(packageName: String): Long? {
        val encoded = prefs.getString("cooldown_$packageName", null) ?: return null
        val decrypted = crypto.decrypt(encoded).getOrElse {
            setRecoveryAnomaly("Encrypted recovery cooldown could not be verified.")
            return null
        }
        return decrypted.toLongOrNull()
    }

    fun saveRecoveryPasscode(passcode: String): Boolean {
        if (passcode.length !in 4..8 || !passcode.all { it.isDigit() }) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashWithSalt(passcode, salt)
        val payload = "${Base64.encodeToString(salt, Base64.NO_WRAP)}:$hash"
        val encrypted = crypto.encrypt(payload).getOrNull() ?: return false
        prefs.edit().putString(KEY_PASSCODE, encrypted).apply()
        return true
    }

    fun verifyRecoveryPasscode(candidate: String): Boolean {
        val encoded = prefs.getString(KEY_PASSCODE, null) ?: return false
        val payload = crypto.decrypt(encoded).getOrElse {
            setRecoveryAnomaly("Encrypted recovery passcode verification failed.")
            return false
        }
        val parts = payload.split(":")
        if (parts.size != 2) return false
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val expectedHash = parts[1]
        val actualHash = hashWithSalt(candidate, salt)
        return MessageDigest.isEqual(
            expectedHash.toByteArray(StandardCharsets.UTF_8),
            actualHash.toByteArray(StandardCharsets.UTF_8)
        )
    }

    fun hasRecoveryPasscode(): Boolean = prefs.contains(KEY_PASSCODE)

    fun clearRecoveryPasscode() {
        prefs.edit().remove(KEY_PASSCODE).apply()
    }

    /**
     * Tracks monotonic wall-clock progression to detect large backward clock rollbacks
     * (e.g., tampering with system clock to bypass daily resets or recovery cooldowns).
     */
    fun checkAndAdvanceTrustedClock(nowEpochMs: Long): Boolean {
        val lastTrusted = prefs.getLong(KEY_LAST_TRUSTED_CLOCK, 0L)
        if (lastTrusted > 0L && nowEpochMs < lastTrusted - CLOCK_ROLLBACK_TOLERANCE_MS) {
            setRecoveryAnomaly("System clock moved backward unexpectedly. Review recovery status.")
            return true
        }
        if (nowEpochMs > lastTrusted) {
            prefs.edit().putLong(KEY_LAST_TRUSTED_CLOCK, nowEpochMs).apply()
        }
        return getRecoveryAnomalyReason() != null
    }

    fun getRecoveryAnomalyReason(): String? = prefs.getString(KEY_RECOVERY_ANOMALY, null)

    fun setRecoveryAnomaly(reason: String) {
        prefs.edit().putString(KEY_RECOVERY_ANOMALY, reason).apply()
    }

    fun clearRecoveryAnomaly(nowEpochMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .remove(KEY_RECOVERY_ANOMALY)
            .putLong(KEY_LAST_TRUSTED_CLOCK, nowEpochMs)
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        crypto.clearKey()
    }

    private fun hashWithSalt(input: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val bytes = digest.digest(input.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    companion object {
        private const val PREFS_NAME = "focus_lock_secure_prefs"
        private const val KEY_PASSCODE = "recovery_passcode_hash"
        private const val KEY_LAST_TRUSTED_CLOCK = "last_trusted_clock_ms"
        private const val KEY_RECOVERY_ANOMALY = "recovery_anomaly_reason"
        const val CLOCK_ROLLBACK_TOLERANCE_MS = 5 * 60_000L
    }
}
