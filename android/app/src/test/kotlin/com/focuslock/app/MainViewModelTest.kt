package com.focuslock.app

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.focuslock.app.ui.MainViewModel
import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.WeekdayMask
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = FocusLockApplication::class)
class MainViewModelTest {

    private lateinit var app: FocusLockApplication
    private lateinit var viewModel: MainViewModel

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        viewModel = MainViewModel(app)
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `allowance, preview cooldown, focus session lifecycle, and data wipe work end-to-end`() = runBlocking {
        awaitCondition { viewModel.uiState.value.isInitialized }

        var savedCallbackCalled = false
        viewModel.saveAllowance(
            packageName = "com.instagram.android",
            appName = "Instagram",
            limitMinutes = 10,
            activeDaysMask = WeekdayMask.EVERY_DAY,
            isPaused = false,
            autoRestrict = true,
            cooldownMinutes = 12,
            onSaved = { savedCallbackCalled = true }
        )
        awaitCondition { savedCallbackCalled }
        assertTrue(savedCallbackCalled)

        val args = viewModel.getAllowanceEditorArgs("com.instagram.android")
        assertNotNull(args)
        assertEquals(10, args?.dailyLimitMinutes)
        assertEquals(12, args?.recoveryCooldownMinutes)

        // Start, pause, resume, and cancel a Focus session
        viewModel.startFocusSession(25, listOf("com.instagram.android"))
        awaitCondition { app.coordinator.activeFocusProgress.value?.status == FocusSessionStatus.RUNNING }
        assertEquals(FocusSessionStatus.RUNNING, app.coordinator.activeFocusProgress.value?.status)

        viewModel.pauseFocusSession()
        awaitCondition { app.coordinator.activeFocusProgress.value?.status == FocusSessionStatus.PAUSED }
        assertEquals(FocusSessionStatus.PAUSED, app.coordinator.activeFocusProgress.value?.status)

        viewModel.resumeFocusSession()
        awaitCondition { app.coordinator.activeFocusProgress.value?.status == FocusSessionStatus.RUNNING }
        assertEquals(FocusSessionStatus.RUNNING, app.coordinator.activeFocusProgress.value?.status)

        viewModel.cancelFocusSession()
        awaitCondition { app.coordinator.activeFocusProgress.value == null }
        assertNull(app.coordinator.activeFocusProgress.value)

        // Update reset schedule
        viewModel.updateResetTime(4, 30)
        awaitCondition {
            runBlocking {
                val cfg = app.repository.getResetConfigOnce()
                cfg.resetHour == 4 && cfg.resetMinute == 30
            }
        }
        val cfg = app.repository.getResetConfigOnce()
        assertEquals(4, cfg.resetHour)
        assertEquals(30, cfg.resetMinute)

        // Wipe all data clears allowances and apps
        viewModel.permanentlyDeleteAllData()
        awaitCondition {
            runBlocking { app.repository.getAllowancesOnce().isEmpty() }
        }
        assertTrue(app.repository.getAllowancesOnce().isEmpty())
        assertFalse(app.recoveryStore.hasRecoveryPasscode())
    }
}
