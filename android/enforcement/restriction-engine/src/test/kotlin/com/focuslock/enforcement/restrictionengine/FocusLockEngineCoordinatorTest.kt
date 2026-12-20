package com.focuslock.enforcement.restrictionengine

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import android.provider.Settings
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.database.FocusLockDatabase
import com.focuslock.core.database.repository.FocusLockDataRepository
import com.focuslock.core.security.KeystoreHealthStatus
import com.focuslock.core.security.SecureRecoveryStore
import com.focuslock.core.security.TextEncryptor
import com.focuslock.enforcement.usagemonitor.AndroidPermissionInspector
import com.focuslock.enforcement.usagemonitor.AndroidUsageMonitor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
class FocusLockEngineCoordinatorTest {

    private lateinit var context: Context
    private lateinit var db: FocusLockDatabase
    private lateinit var repository: FocusLockDataRepository
    private lateinit var permissionInspector: AndroidPermissionInspector
    private lateinit var usageMonitor: AndroidUsageMonitor
    private lateinit var recoveryStore: SecureRecoveryStore
    private lateinit var notifications: RecordingNotificationDispatcher
    private lateinit var coordinator: FocusLockEngineCoordinator
    private var fakeNowMs: Long = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FocusLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FocusLockDataRepository(db, clockMs = { fakeNowMs }, zoneProvider = { ZoneId.of("UTC") })
        permissionInspector = AndroidPermissionInspector(
            context = context,
            accessibilityServiceClassName = "com.focuslock.app.service.FocusLockAccessibilityService"
        )
        grantUsageAndAccessibility()

        usageMonitor = AndroidUsageMonitor(
            context = context,
            repository = repository,
            permissionInspector = permissionInspector,
            clockMs = { fakeNowMs },
            zoneProvider = { ZoneId.of("UTC") }
        )
        recoveryStore = SecureRecoveryStore(context, TestAesEncryptor()).also { it.clearAll() }
        notifications = RecordingNotificationDispatcher()
        coordinator = FocusLockEngineCoordinator(
            repository = repository,
            usageMonitor = usageMonitor,
            permissionInspector = permissionInspector,
            recoveryStore = recoveryStore,
            notificationDispatcher = notifications,
            clockMs = { fakeNowMs },
            zoneProvider = { ZoneId.of("UTC") }
        )
        coordinator.setAccessibilityServiceBound(true)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `exhausted allowance notifies once per day and respects deliberate recovery cooldown`() = runTest {
        repository.ensureDefaultsInitialized()
        repository.saveAllowance("com.instagram.android", "Instagram", 10, 127, false, true, 5)
        repository.upsertDailyUsageRecordsDirect("2026-12-07", mapOf("com.instagram.android" to (600L to fakeNowMs)))

        val snapshots = coordinator.refreshAll()
        val insta = snapshots.first { it.packageName == "com.instagram.android" }
        assertEquals(RestrictionEngineState.RESTRICTION_ACTIVE, insta.restrictionState)
        assertNotNull(coordinator.evaluateForegroundPackage("com.instagram.android"))
        assertEquals(1, notifications.limitReachedCalls.size)

        // Second refresh same day does not duplicate notification
        coordinator.refreshAll()
        assertEquals(1, notifications.limitReachedCalls.size)

        // Deliberate recovery pause unblocks foreground checks until cooldown expires
        coordinator.applyDeliberateRecoveryPause("com.instagram.android", cooldownMinutes = 5)
        assertNull(coordinator.evaluateForegroundPackage("com.instagram.android"))

        fakeNowMs += 6 * 60_000L
        coordinator.refreshAll()
        assertNotNull(coordinator.evaluateForegroundPackage("com.instagram.android"))
    }

    @Test
    fun `focus session locks selected app, expires cleanly, and leaves allowance unchanged`() = runTest {
        repository.ensureDefaultsInitialized()
        repository.saveAllowance("com.instagram.android", "Instagram", 10, 127, false, true, 5)
        repository.upsertDailyUsageRecordsDirect("2026-12-07", mapOf("com.instagram.android" to (240L to fakeNowMs)))

        repository.startFocusSession("25m Focus", 25, listOf("com.instagram.android")).getOrThrow()
        coordinator.refreshAll()

        val block = coordinator.evaluateForegroundPackage("com.instagram.android")
        assertNotNull(block)
        assertEquals(LockScreenReason.FOCUS_SESSION_ACTIVE, block?.reason)

        // Advance clock past 25 minutes -> evaluateForegroundPackage refuses stale block immediately & reconcile fires completion
        fakeNowMs += 26 * 60_000L
        assertNull(coordinator.evaluateForegroundPackage("com.instagram.android"))

        coordinator.refreshAll()
        assertEquals(1, notifications.focusCompletedCalls.size)
        val insta = coordinator.managedApps.value.first { it.packageName == "com.instagram.android" }
        assertEquals(RestrictionEngineState.MONITORING, insta.restrictionState)
        assertEquals(240L, insta.consumedSeconds)
    }

    @Test
    fun `launch failure transitions to RESTRICTION_FAILED and clock rollback triggers RECOVERY_REQUIRED`() = runTest {
        repository.ensureDefaultsInitialized()
        repository.saveAllowance("com.instagram.android", "Instagram", 10, 127, false, true, 5)
        repository.upsertDailyUsageRecordsDirect("2026-12-07", mapOf("com.instagram.android" to (600L to fakeNowMs)))
        coordinator.refreshAll()

        coordinator.reportRestrictionLaunchFailure("com.instagram.android", "Background launch denied")
        assertEquals(
            RestrictionEngineState.RESTRICTION_FAILED,
            coordinator.managedApps.value.first { it.packageName == "com.instagram.android" }.restrictionState
        )

        // Advance then roll clock backward by 30 minutes
        fakeNowMs += 60 * 60_000L
        coordinator.refreshAll()
        fakeNowMs -= 30 * 60_000L
        coordinator.refreshAll()

        assertEquals(
            RestrictionEngineState.RECOVERY_REQUIRED,
            coordinator.managedApps.value.first { it.packageName == "com.instagram.android" }.restrictionState
        )
        assertNotNull(coordinator.recoveryAnomalyReason.value)

        coordinator.resolveRecoveryIssues()
        assertNull(coordinator.recoveryAnomalyReason.value)
        assertEquals(
            RestrictionEngineState.RESTRICTION_ACTIVE,
            coordinator.managedApps.value.first { it.packageName == "com.instagram.android" }.restrictionState
        )
    }

    @Test
    fun `payment-safe overlay guard activates RESTRICTION_ACTIVE without accessibility service`() = runTest {
        // Disable accessibility completely and grant overlay + monitor service instead
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        Shadows.shadowOf(context as android.app.Application)
        // Robolectric Settings.canDrawOverlays checks AppOps / ShadowSettings
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        coordinator.setAccessibilityServiceBound(false)
        coordinator.setMonitorServiceRunning(true)

        repository.ensureDefaultsInitialized()
        repository.saveAllowance("com.instagram.android", "Instagram", 10, 127, false, true, 5)
        repository.upsertDailyUsageRecordsDirect("2026-12-07", mapOf("com.instagram.android" to (600L to fakeNowMs)))

        val snapshots = coordinator.refreshAll()
        val insta = snapshots.first { it.packageName == "com.instagram.android" }
        assertEquals(RestrictionEngineState.RESTRICTION_ACTIVE, insta.restrictionState)
        assertTrue(coordinator.hasActiveProtections())
        assertNotNull(coordinator.evaluateForegroundPackage("com.instagram.android"))
    }

    private fun grantUsageAndAccessibility() {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        Shadows.shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_ALLOWED
        )
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "${context.packageName}/com.focuslock.app.service.FocusLockAccessibilityService"
        )
    }
}

private class RecordingNotificationDispatcher : FocusLockNotificationDispatcher {
    val focusCompletedCalls = mutableListOf<Pair<String, Int>>()
    val limitReachedCalls = mutableListOf<String>()
    val dailyResetCalls = mutableListOf<String>()

    override fun notifyFocusCompleted(sessionLabel: String, durationMinutes: Int) {
        focusCompletedCalls += sessionLabel to durationMinutes
    }

    override fun notifyLimitReached(packageName: String, appName: String, dailyLimitMinutes: Int) {
        limitReachedCalls += packageName
    }

    override fun notifyDailyReset(dayKey: String) {
        dailyResetCalls += dayKey
    }
}

private class TestAesEncryptor : TextEncryptor {
    private val secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun checkHealth() = KeystoreHealthStatus(true, true, "Test")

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

    override fun clearKey(): Result<Unit> = Result.success(Unit)
}
