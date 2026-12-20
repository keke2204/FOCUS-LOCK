package com.focuslock.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.designsystem.theme.FocusLockTheme
import com.focuslock.feature.restriction.RestrictionScreen
import com.focuslock.feature.restriction.RestrictionScreenModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class RestrictionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as FocusLockApplication

        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty().ifBlank { targetPackage }
        val reason = intent.getStringExtra(EXTRA_REASON)
            ?.let { runCatching { LockScreenReason.valueOf(it) }.getOrNull() }
            ?: LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED
        val engineState = intent.getStringExtra(EXTRA_ENGINE_STATE)
            ?.let { runCatching { RestrictionEngineState.valueOf(it) }.getOrNull() }
            ?: RestrictionEngineState.RESTRICTION_ACTIVE
        val nextResetEpochMs = intent.getLongExtra(EXTRA_NEXT_RESET_MS, System.currentTimeMillis() + 3600_000L)
        val initialFocusRemaining = intent.getLongExtra(EXTRA_FOCUS_REMAINING_SEC, 0L)

        setContent {
            val scope = rememberCoroutineScope()
            var allowanceMin by remember { mutableIntStateOf(10) }
            var consumedMin by remember { mutableIntStateOf(10) }
            var cooldownMin by remember { mutableIntStateOf(5) }
            var hasPasscode by remember { mutableStateOf(app.recoveryStore.hasRecoveryPasscode()) }
            var remainingSeconds by remember {
                mutableLongStateOf(
                    if (reason == LockScreenReason.FOCUS_SESSION_ACTIVE) {
                        initialFocusRemaining
                    } else {
                        ((nextResetEpochMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                    }
                )
            }

            LaunchedEffect(targetPackage) {
                val snapshot = app.coordinator.managedApps.value.firstOrNull { it.packageName == targetPackage }
                if (snapshot != null) {
                    allowanceMin = snapshot.dailyAllowanceMinutes
                    consumedMin = (snapshot.consumedSeconds / 60L).toInt()
                }
                val allow = app.repository.getAllowancesOnce().firstOrNull { it.packageName == targetPackage }
                if (allow != null) {
                    cooldownMin = allow.recoveryCooldownMinutes
                }
                hasPasscode = app.recoveryStore.hasRecoveryPasscode()
            }

            LaunchedEffect(reason, nextResetEpochMs) {
                while (remainingSeconds > 0L) {
                    delay(1000L)
                    remainingSeconds = (remainingSeconds - 1L).coerceAtLeast(0L)
                }
            }

            val zdt = Instant.ofEpochMilli(nextResetEpochMs).atZone(ZoneId.systemDefault())
            val nextResetFormatted = DurationFormatter.formatResetTime(zdt.hour, zdt.minute)

            val navigateToHome = {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(homeIntent)
                finish()
            }

            BackHandler(onBack = navigateToHome)

            FocusLockTheme {
                RestrictionScreen(
                    model = RestrictionScreenModel(
                        packageName = targetPackage,
                        appName = appName,
                        reason = reason,
                        engineState = engineState,
                        nextResetFormatted = nextResetFormatted,
                        remainingLockSeconds = remainingSeconds,
                        dailyAllowanceMinutes = allowanceMin,
                        consumedMinutes = consumedMin,
                        recoveryCooldownMinutes = cooldownMin,
                        requiresRecoveryPasscode = hasPasscode
                    ),
                    onReturnHome = navigateToHome,
                    onOpenPermissions = {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        finish()
                    },
                    onOpenSecurityRecovery = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_SECURITY, true)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                        )
                        finish()
                    },
                    onExecuteDeliberateRecovery = { pkg ->
                        scope.launch {
                            app.coordinator.applyDeliberateRecoveryPause(pkg, cooldownMin)
                            finish()
                        }
                    },
                    onVerifyRecoveryPasscode = { candidate ->
                        app.recoveryStore.verifyRecoveryPasscode(candidate)
                    }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_REASON = "extra_reason"
        private const val EXTRA_ENGINE_STATE = "extra_engine_state"
        private const val EXTRA_NEXT_RESET_MS = "extra_next_reset_ms"
        private const val EXTRA_FOCUS_REMAINING_SEC = "extra_focus_remaining_sec"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String,
            reasonName: String,
            engineStateName: String,
            nextResetEpochMs: Long,
            focusRemainingSeconds: Long
        ): Intent = Intent(context, RestrictionActivity::class.java).apply {
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_REASON, reasonName)
            putExtra(EXTRA_ENGINE_STATE, engineStateName)
            putExtra(EXTRA_NEXT_RESET_MS, nextResetEpochMs)
            putExtra(EXTRA_FOCUS_REMAINING_SEC, focusRemainingSeconds)
        }
    }
}
