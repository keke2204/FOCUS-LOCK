package com.focuslock.enforcement.resetscheduler

import android.app.Application
import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.focuslock.core.common.time.DailyPeriodResolver
import com.focuslock.core.database.FocusLockDatabase
import com.focuslock.core.database.entity.ResetConfigurationEntity
import com.focuslock.core.database.repository.FocusLockDataRepository
import com.focuslock.core.security.KeystoreHealthStatus
import com.focuslock.core.security.SecureRecoveryStore
import com.focuslock.core.security.TextEncryptor
import com.focuslock.enforcement.restrictionengine.FocusLockEngineCoordinator
import com.focuslock.enforcement.restrictionengine.FocusLockNotificationDispatcher
import com.focuslock.enforcement.usagemonitor.AndroidPermissionInspector
import com.focuslock.enforcement.usagemonitor.AndroidUsageMonitor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(application = TestResetApp::class)
class DailyResetWorkerTest {

    private lateinit var app: TestResetApp

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        app.initDependencies()
        // Force WorkManager initialization in Robolectric
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @After
    fun tearDown() {
        app.db.close()
    }

    @Test
    fun `daily reset worker reconciles crossed day key and sends reset notification`() = runTest {
        val yesterdayKey = DailyPeriodResolver.recentDayKeys(
            now = Instant.now(),
            resetHour = 0,
            resetMinute = 0,
            days = 2,
            zoneId = ZoneId.systemDefault()
        ).first()
        val todayKey = DailyPeriodResolver.resolveWindow(
            now = Instant.now(),
            resetHour = 0,
            resetMinute = 0,
            zoneId = ZoneId.systemDefault()
        ).dayKey

        app.db.resetConfigurationDao().upsert(
            ResetConfigurationEntity(
                id = 1,
                resetHour = 0,
                resetMinute = 0,
                timezoneId = ZoneId.systemDefault().id,
                lastResetDayKey = yesterdayKey,
                lastResetEpochMs = System.currentTimeMillis() - 86_400_000L,
                updatedAtEpochMs = System.currentTimeMillis() - 86_400_000L
            )
        )

        val worker = TestListenableWorkerBuilder<DailyResetWorker>(app).build()
        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(todayKey, app.repository.getResetConfigOnce().lastResetDayKey)
        assertEquals(listOf(todayKey), app.notifiedResetDays)
    }
}

class TestResetApp : Application(), ResetDependenciesProvider {
    lateinit var db: FocusLockDatabase
    lateinit var repository: FocusLockDataRepository
    lateinit var coordinator: FocusLockEngineCoordinator
    val notifiedResetDays = mutableListOf<String>()

    private val dispatcher = object : FocusLockNotificationDispatcher {
        override fun notifyDailyReset(dayKey: String) {
            notifiedResetDays += dayKey
        }
    }

    fun initDependencies() {
        db = Room.inMemoryDatabaseBuilder(this, FocusLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = FocusLockDataRepository(db)
        val inspector = AndroidPermissionInspector(this, "com.focuslock.app.service.FocusLockAccessibilityService")
        val usageMonitor = AndroidUsageMonitor(this, repository, inspector)
        val recoveryStore = SecureRecoveryStore(this, NoOpEncryptor())
        coordinator = FocusLockEngineCoordinator(
            repository = repository,
            usageMonitor = usageMonitor,
            permissionInspector = inspector,
            recoveryStore = recoveryStore,
            notificationDispatcher = dispatcher
        )
    }

    override fun dataRepository(): FocusLockDataRepository = repository
    override fun engineCoordinator(): FocusLockEngineCoordinator = coordinator
    override fun notificationDispatcher(): FocusLockNotificationDispatcher = dispatcher
}

private class NoOpEncryptor : TextEncryptor {
    override fun checkHealth() = KeystoreHealthStatus(true, true, "Test")
    override fun encrypt(plaintext: String) = Result.success(Base64.encodeToString(plaintext.toByteArray(), Base64.NO_WRAP))
    override fun decrypt(encoded: String) = Result.success(String(Base64.decode(encoded, Base64.NO_WRAP)))
    override fun clearKey() = Result.success(Unit)
}
