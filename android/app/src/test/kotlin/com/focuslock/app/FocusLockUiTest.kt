package com.focuslock.app

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.common.model.ThemeMode
import com.focuslock.core.common.model.UsageMonitoringStatus
import com.focuslock.core.database.entity.SelectedApplicationEntity
import com.focuslock.core.designsystem.theme.FocusLockTheme
import com.focuslock.core.security.KeystoreHealthStatus
import com.focuslock.feature.allowance.AllowanceEditorArgs
import com.focuslock.feature.allowance.AllowanceEditorScreen
import com.focuslock.feature.appselection.AppManagementScreen
import com.focuslock.feature.focus.FocusScreen
import com.focuslock.feature.home.HomeScreen
import com.focuslock.feature.home.HomeUiState
import com.focuslock.feature.insights.InsightsScreen
import com.focuslock.feature.insights.InsightsUiState
import com.focuslock.feature.onboarding.OnboardingScreen
import com.focuslock.feature.restriction.RestrictionScreen
import com.focuslock.feature.restriction.RestrictionScreenModel
import com.focuslock.feature.security.SecurityCentreScreen
import com.focuslock.feature.security.SecurityCentreUiState
import com.focuslock.feature.settings.SettingsScreen
import com.focuslock.feature.settings.SettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class FocusLockUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val grantedPermissions = PermissionOverview(
        usageAccess = PermissionGrantState.GRANTED,
        accessibilityService = PermissionGrantState.GRANTED,
        notifications = PermissionGrantState.GRANTED,
        checkedAtEpochMs = 1_000L
    )

    private val sampleInstagram = ManagedAppSnapshot(
        packageName = "com.instagram.android",
        appName = "Instagram",
        isSelected = true,
        isInstalled = true,
        dailyAllowanceMinutes = 10,
        consumedSeconds = 600L,
        remainingSeconds = 0L,
        isPaused = false,
        activeDaysMask = 127,
        restrictionState = RestrictionEngineState.RESTRICTION_ACTIVE,
        lastUpdatedEpochMs = 1_000L
    )

    @Test
    fun homeDashboard_displaysRemainingAllowanceAndActiveRestrictions() {
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                HomeScreen(
                    state = HomeUiState(
                        greeting = "Good morning",
                        dateLabel = "Monday, Dec 7",
                        managedApps = listOf(sampleInstagram),
                        permissions = grantedPermissions,
                        activeFocus = null,
                        weeklyPreview = emptyList(),
                        resetTimeFormatted = "12:00 AM"
                    ),
                    onStartQuickFocus = {},
                    onOpenAppAllowance = {},
                    onOpenAppsTab = {},
                    onOpenPermissions = {},
                    onOpenInsights = {},
                    onOpenFocusTab = {},
                    onInspectRestriction = {}
                )
            }
        }

        composeRule.onNodeWithText("REMAINING ALLOWANCE TODAY").assertIsDisplayed()
        composeRule.onNodeWithText("Active restrictions").assertIsDisplayed()
    }

    @Test
    fun restrictionScreen_displaysTimeIsUpAndRequiresDeliberatePhraseAndPasscode() {
        var recoveryTriggered = false
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                RestrictionScreen(
                    model = RestrictionScreenModel(
                        packageName = "com.instagram.android",
                        appName = "Instagram",
                        reason = LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED,
                        engineState = RestrictionEngineState.RESTRICTION_ACTIVE,
                        nextResetFormatted = "12:00 AM",
                        remainingLockSeconds = 3600L,
                        dailyAllowanceMinutes = 10,
                        consumedMinutes = 10,
                        recoveryCooldownMinutes = 5,
                        requiresRecoveryPasscode = true
                    ),
                    onReturnHome = {},
                    onOpenPermissions = {},
                    onOpenSecurityRecovery = {},
                    onExecuteDeliberateRecovery = { recoveryTriggered = true },
                    onVerifyRecoveryPasscode = { it == "4829" }
                )
            }
        }

        composeRule.onNodeWithText("TIME IS UP.").assertIsDisplayed()
        composeRule.onNodeWithText("Need emergency access? Deliberate recovery").performClick()
        composeRule.onNodeWithText("ALLOW 5 MIN").assertIsDisplayed()

        composeRule.onNodeWithText("Type confirmation phrase").performTextInput("ALLOW 5 MIN")
        composeRule.onNodeWithText("Enter recovery passcode").performTextInput("0000")
        composeRule.onNodeWithText("Confirm Pause").performClick()
        assertFalse(recoveryTriggered)
        composeRule.onNodeWithText("Incorrect recovery passcode.").assertIsDisplayed()

        // Clear wrong passcode by testing valid match flow on a clean passcode entry
        composeRule.onNodeWithText("Stay Locked").performClick()
        composeRule.onNodeWithText("Need emergency access? Deliberate recovery").performClick()
        composeRule.onNodeWithText("Type confirmation phrase").performTextInput("ALLOW 5 MIN")
        composeRule.onNodeWithText("Enter recovery passcode").performTextInput("4829")
        composeRule.onNodeWithText("Confirm Pause").performClick()
        assertTrue(recoveryTriggered)
    }

    @Test
    fun restrictionScreen_coversRemainingStatesIncludingRecoveryAndFailed() {
        val states = listOf(
            LockScreenReason.FOCUS_SESSION_ACTIVE to "STAY IN FOCUS.",
            LockScreenReason.PERMISSION_REVOKED to "PROTECTION PAUSED.",
            LockScreenReason.MONITORING_UNAVAILABLE to "USAGE UNAVAILABLE.",
            LockScreenReason.RESTRICTION_NOT_CONFIRMED to "AWAITING CONFIRMATION.",
            LockScreenReason.RESTRICTION_REQUEST_FAILED to "ENFORCEMENT FAILED.",
            LockScreenReason.RECOVERY_REQUIRED to "RECOVERY NEEDED."
        )
        val activeReason = mutableStateOf(states.first().first)

        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                RestrictionScreen(
                    model = RestrictionScreenModel(
                        packageName = "com.instagram.android",
                        appName = "Instagram",
                        reason = activeReason.value,
                        engineState = RestrictionEngineState.RECOVERY_REQUIRED,
                        nextResetFormatted = "12:00 AM",
                        remainingLockSeconds = 0L,
                        dailyAllowanceMinutes = 10,
                        consumedMinutes = 0,
                        recoveryCooldownMinutes = 5
                    ),
                    onReturnHome = {},
                    onOpenPermissions = {},
                    onOpenSecurityRecovery = {},
                    onExecuteDeliberateRecovery = {}
                )
            }
        }

        states.forEach { (reason, headline) ->
            composeRule.runOnIdle { activeReason.value = reason }
            composeRule.waitForIdle()
            composeRule.onNodeWithText(headline).assertIsDisplayed()
        }
    }

    @Test
    fun focusScreen_rendersPresetsAndEmptyHistoryWithoutFakeData() {
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                FocusScreen(
                    activeSession = null,
                    completedBannerSession = null,
                    eligibleApps = emptyList(),
                    history = emptyList(),
                    canEnforceForegroundLock = false,
                    onStartSession = { _, _ -> },
                    onPauseSession = {},
                    onResumeSession = {},
                    onCancelSession = {},
                    onDismissCompletion = {}
                )
            }
        }
        composeRule.onNodeWithText("Focus Mode").assertIsDisplayed()
        composeRule.onNodeWithText("25m").assertIsDisplayed()
        composeRule.onNodeWithText("45m").assertIsDisplayed()
        composeRule.onNodeWithText("60m").assertIsDisplayed()
    }

    @Test
    fun insightsScreen_labelsEstimatedTimeSavedAndEmptyStateHonestly() {
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                InsightsScreen(
                    state = InsightsUiState(
                        dateRangeLabel = "2026-12-01 – 2026-12-07",
                        dailyHistory = emptyList(),
                        appBreakdowns = emptyList(),
                        focusHistory = emptyList(),
                        adherencePercent = null,
                        estimatedTimeSavedMinutes = 0,
                        permissions = grantedPermissions
                    ),
                    onOpenPermissions = {}
                )
            }
        }
        composeRule.onNodeWithText("Estimated time saved").assertIsDisplayed()
        composeRule.onNodeWithText("ESTIMATE").assertIsDisplayed()
        composeRule.onNodeWithText("No usage data recorded yet for this 7-day range.").assertIsDisplayed()
    }

    @Test
    fun onboardingScreen_walksThroughStepsAndAllowsAppSelection() {
        var finished = false
        var toggledPkg: String? = null
        val apps = listOf(
            SelectedApplicationEntity(
                packageName = "com.instagram.android",
                appName = "Instagram",
                isSelected = false,
                isInstalled = true,
                selectedAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )

        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                OnboardingScreen(
                    permissions = grantedPermissions,
                    installedApps = apps,
                    onRequestUsageAccess = {},
                    onRequestAccessibility = {},
                    onToggleAppSelection = { app, _ -> toggledPkg = app.packageName },
                    onFinishOnboarding = { finished = true },
                    onSkipOnboarding = {}
                )
            }
        }

        composeRule.onNodeWithText("STEP 1 OF 4").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("STEP 2 OF 4").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("STEP 3 OF 4").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("STEP 4 OF 4").assertIsDisplayed()

        composeRule.onNodeWithText("Instagram").performClick()
        assertEquals("com.instagram.android", toggledPkg)
        composeRule.onNodeWithText("Enter FOCUS LOCK").performClick()
        assertTrue(finished)
    }

    @Test
    fun appManagementScreen_displaysConfiguredApps() {
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                AppManagementScreen(
                    apps = listOf(sampleInstagram),
                    onToggleSelect = { _, _ -> },
                    onEditAllowance = {},
                    onRefreshApps = {}
                )
            }
        }
        composeRule.onNodeWithText("Applications").assertIsDisplayed()
        composeRule.onNodeWithText("Instagram").assertIsDisplayed()
    }

    @Test
    fun allowanceEditorScreen_supportsPresetSelectionAndSavingLimits() {
        var savedLimit = -1
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                AllowanceEditorScreen(
                    args = AllowanceEditorArgs(
                        packageName = "com.instagram.android",
                        appName = "Instagram",
                        dailyLimitMinutes = 30,
                        activeDaysMask = 127,
                        isPaused = false,
                        autoRestrict = true,
                        recoveryCooldownMinutes = 5,
                        consumedSecondsToday = 120L,
                        resetTimeFormatted = "12:00 AM"
                    ),
                    onSave = { limit, _, _, _, _ -> savedLimit = limit },
                    onRemoveApp = {},
                    onOpenResetSettings = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("10m"))
        composeRule.onNodeWithText("10m").performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Save Allowance"))
        composeRule.onNodeWithText("Save Allowance").performClick()
        assertEquals(10, savedLimit)
    }

    @Test
    fun securityCentreScreen_requiresConfirmationBeforeDeletingAndSurfacesRecoveryBanner() {
        var deleted = false
        var resolved = false
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                SecurityCentreScreen(
                    state = SecurityCentreUiState(
                        permissions = grantedPermissions,
                        isAccessibilityServiceBound = true,
                        monitoringStatus = UsageMonitoringStatus.ACTIVE,
                        keystoreHealth = KeystoreHealthStatus(true, true, "OK"),
                        recoveryAnomalyReason = "Clock rollback detected"
                    ),
                    onOpenUsageAccessSettings = {},
                    onOpenAccessibilitySettings = {},
                    onOpenNotificationSettings = {},
                    onOpenAppSystemSettings = {},
                    onReconcileNow = {},
                    onExportData = {},
                    onDeleteAllData = { deleted = true },
                    onBack = {},
                    onResolveRecovery = { resolved = true }
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Complete Recovery Review & Reconcile"))
        composeRule.onNodeWithText("Complete Recovery Review & Reconcile").performClick()
        assertTrue(resolved)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Delete All Local Data"))
        composeRule.onNodeWithText("Delete All Local Data").performClick()
        assertFalse(deleted)
        composeRule.onNodeWithText("Delete all local data?").assertIsDisplayed()
        composeRule.onNodeWithText("Delete Permanently").performClick()
        assertTrue(deleted)
    }

    @Test
    fun settingsScreen_rendersAtLargeFontScale2xWithoutCrashing() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 2.0f)) {
                FocusLockTheme(forceReduceMotion = true) {
                    SettingsScreen(
                        state = SettingsUiState(
                            resetHour = 0,
                            resetMinute = 0,
                            timezoneId = "UTC",
                            themeMode = ThemeMode.PRECISION_DARK,
                            notificationsEnabled = true,
                            permissions = grantedPermissions,
                            appVersionName = "1.0.0",
                            hasRecoveryPasscode = false
                        ),
                        onUpdateResetTime = { _, _ -> },
                        onUpdateThemeMode = {},
                        onToggleNotifications = {},
                        onOpenSecurityCentre = {},
                        onOpenPermissions = {},
                        onExportData = {},
                        onPermanentDeleteAll = {},
                        onSaveRecoveryPasscode = { true },
                        onClearRecoveryPasscode = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Deliberate recovery passcode"))
        composeRule.onNodeWithText("Deliberate recovery passcode").assertIsDisplayed()
    }

    @Test
    fun securityCentreScreen_displaysUpiWarningWhenAccessibilityEnabled() {
        composeRule.setContent {
            FocusLockTheme(forceReduceMotion = true) {
                SecurityCentreScreen(
                    state = SecurityCentreUiState(
                        permissions = grantedPermissions,
                        isAccessibilityServiceBound = true,
                        monitoringStatus = UsageMonitoringStatus.ACTIVE,
                        keystoreHealth = KeystoreHealthStatus(true, true, "OK"),
                        isMonitorServiceRunning = false
                    ),
                    onOpenUsageAccessSettings = {},
                    onOpenAccessibilitySettings = {},
                    onOpenNotificationSettings = {},
                    onOpenAppSystemSettings = {},
                    onReconcileNow = {},
                    onExportData = {},
                    onDeleteAllData = {},
                    onBack = {},
                    onOpenOverlaySettings = {}
                )
            }
        }
        composeRule.onNodeWithText("UPI / Google Pay safety advisory").assertIsDisplayed()
        composeRule.onNodeWithText("Turn Off in Accessibility Settings").assertIsDisplayed()
    }
}
