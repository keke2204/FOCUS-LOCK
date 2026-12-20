package com.focuslock.core.security

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
class SecureRecoveryStoreTest {

    private lateinit var context: Context
    private lateinit var encryptor: InMemoryAesGcmEncryptor
    private lateinit var store: SecureRecoveryStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        encryptor = InMemoryAesGcmEncryptor()
        store = SecureRecoveryStore(context, encryptor)
        store.clearAll()
    }

    @Test
    fun `passcode save verify and clear enforce salted hash validation`() {
        assertFalse(store.hasRecoveryPasscode())
        assertFalse(store.saveRecoveryPasscode("12"))
        assertFalse(store.saveRecoveryPasscode("abcd"))

        assertTrue(store.saveRecoveryPasscode("4829"))
        assertTrue(store.hasRecoveryPasscode())
        assertTrue(store.verifyRecoveryPasscode("4829"))
        assertFalse(store.verifyRecoveryPasscode("0000"))

        store.clearRecoveryPasscode()
        assertFalse(store.hasRecoveryPasscode())
        assertFalse(store.verifyRecoveryPasscode("4829"))
    }

    @Test
    fun `recovery cooldown encrypts round-trip and flags tampered ciphertext`() {
        val untilMs = 1_800_000_000_000L
        assertTrue(store.saveRecoveryCooldownUntil("com.instagram.android", untilMs))
        assertEquals(untilMs, store.getRecoveryCooldownUntil("com.instagram.android"))
        assertNull(store.getRecoveryAnomalyReason())

        // Corrupt stored ciphertext directly to simulate tampering
        val prefs = context.getSharedPreferences("focus_lock_secure_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("cooldown_com.instagram.android", "corrupted_base64_value").apply()

        assertNull(store.getRecoveryCooldownUntil("com.instagram.android"))
        assertNotNull(store.getRecoveryAnomalyReason())
    }

    @Test
    fun `trusted clock detects significant backward rollback and clears cleanly`() {
        val t0 = 1_765_100_000_000L
        assertFalse(store.checkAndAdvanceTrustedClock(t0))
        // Minor backward drift within tolerance (2 min) does not trigger anomaly
        assertFalse(store.checkAndAdvanceTrustedClock(t0 - 120_000L))
        // Significant backward rollback (20 min) triggers anomaly
        assertTrue(store.checkAndAdvanceTrustedClock(t0 - 20 * 60_000L))
        assertNotNull(store.getRecoveryAnomalyReason())

        store.clearRecoveryAnomaly(t0)
        assertNull(store.getRecoveryAnomalyReason())
    }
}

private class InMemoryAesGcmEncryptor : TextEncryptor {
    private var secretKey: SecretKey = generateKey()

    override fun checkHealth(): KeystoreHealthStatus =
        KeystoreHealthStatus(keystoreAvailable = true, keyAliasPresent = true, detail = "Test AES-256-GCM")

    override fun encrypt(plaintext: String): Result<String> = runCatching {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(encoded: String): Result<String> = runCatching {
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        val ivSize = raw[0].toInt() and 0xFF
        val iv = raw.copyOfRange(1, 1 + ivSize)
        val ciphertext = raw.copyOfRange(1 + ivSize, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }

    override fun clearKey(): Result<Unit> = runCatching {
        secretKey = generateKey()
    }

    private fun generateKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
