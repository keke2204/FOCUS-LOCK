package com.focuslock.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.focuslock.core.designsystem.components.FocusLockBottomBar
import com.focuslock.core.designsystem.components.MainNavDestination
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.FocusLockTheme
import com.focuslock.core.designsystem.theme.LocalFocusLockColors
import com.focuslock.core.designsystem.theme.LocalFocusLockMotion
import com.focuslock.feature.allowance.AllowanceEditorArgs
import com.focuslock.feature.allowance.AllowanceEditorScreen
import com.focuslock.feature.appselection.AppManagementScreen
import com.focuslock.feature.focus.FocusScreen
import com.focuslock.feature.home.HomeScreen
import com.focuslock.feature.insights.InsightsScreen
import com.focuslock.feature.onboarding.OnboardingScreen
import com.focuslock.feature.restriction.RestrictionScreen
import com.focuslock.feature.security.SecurityCentreScreen
import com.focuslock.feature.settings.SettingsScreen
import kotlinx.coroutines.flow.collectLatest

private object Routes {
    const val ONBOARDING = "onboarding"
    const val ALLOWANCE = "allowance/{packageName}"
    const val SECURITY = "security"
    const val RESTRICTION_PREVIEW = "restriction/{packageName}"

    fun allowance(pkg: String) = "allowance/$pkg"
    fun restriction(pkg: String) = "restriction/$pkg"
}

@Composable
fun FocusLockAppRoot(
    viewModel: MainViewModel,
    openSecurityInitially: Boolean = false
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.onAppResumed()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.ShareExportFile -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Export FOCUS LOCK Data"))
                }
            }
        }
    }

    FocusLockTheme(themeMode = state.themeMode) {
        val colors = LocalFocusLockColors.current
        val motion = LocalFocusLockMotion.current

        if (!state.isInitialized) {
            // Precision Minimalism Splash View
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "FOCUS LOCK",
                        style = FocusLockTextStyles.Display,
                        color = colors.primaryText
                    )
                    Text(
                        text = "Your time. Your rules. Zero distractions.",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.primaryAccent
                    )
                }
            }
            return@FocusLockTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        val mainRoutes = remember { MainNavDestination.entries.map { it.route }.toSet() }
        val showBottomBar = state.onboardingCompleted && currentRoute in mainRoutes

        LaunchedEffect(openSecurityInitially, state.onboardingCompleted) {
            if (openSecurityInitially && state.onboardingCompleted) {
                navController.navigate(Routes.SECURITY)
            }
        }

        val startDestination = if (state.onboardingCompleted) {
            MainNavDestination.HOME.route
        } else {
            Routes.ONBOARDING
        }

        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    FocusLockBottomBar(
                        currentRoute = currentRoute,
                        onSelectDestination = { dest ->
                            navController.navigate(dest.route) {
                                popUpTo(MainNavDestination.HOME.route) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                enterTransition = {
                    if (motion.screenTransitionMs == 0) EnterTransition.None
                    else fadeIn(animationSpec = tween(motion.screenTransitionMs))
                },
                exitTransition = {
                    if (motion.screenTransitionMs == 0) ExitTransition.None
                    else fadeOut(animationSpec = tween(motion.screenTransitionMs))
                }
            ) {
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        permissions = state.permissions,
                        installedApps = state.installedEntities,
                        onRequestUsageAccess = { context.startActivity(viewModel.createUsageAccessIntent()) },
                        onRequestAccessibility = { context.startActivity(viewModel.createAccessibilityIntent()) },
                        onToggleAppSelection = { appEntity, selected ->
                            viewModel.toggleAppSelection(appEntity.packageName, appEntity.appName, selected)
                        },
                        onFinishOnboarding = {
                            viewModel.completeOnboarding()
                            navController.navigate(MainNavDestination.HOME.route) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        },
                        onSkipOnboarding = {
                            viewModel.completeOnboarding()
                            navController.navigate(MainNavDestination.HOME.route) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        },
                        onRequestOverlayAccess = { context.startActivity(viewModel.createOverlaySettingsIntent()) }
                    )
                }

                composable(MainNavDestination.HOME.route) {
                    HomeScreen(
                        state = state.homeUiState,
                        onStartQuickFocus = {
                            viewModel.startQuick25mFocus()
                            navController.navigate(MainNavDestination.FOCUS.route) {
                                popUpTo(MainNavDestination.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenAppAllowance = { pkg -> navController.navigate(Routes.allowance(pkg)) },
                        onOpenAppsTab = {
                            navController.navigate(MainNavDestination.APPS.route) {
                                popUpTo(MainNavDestination.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenPermissions = { navController.navigate(Routes.SECURITY) },
                        onOpenInsights = {
                            navController.navigate(MainNavDestination.INSIGHTS.route) {
                                popUpTo(MainNavDestination.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenFocusTab = {
                            navController.navigate(MainNavDestination.FOCUS.route) {
                                popUpTo(MainNavDestination.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onInspectRestriction = { pkg -> navController.navigate(Routes.restriction(pkg)) }
                    )
                }

                composable(MainNavDestination.APPS.route) {
                    AppManagementScreen(
                        apps = state.managedApps,
                        onToggleSelect = { app, selected ->
                            viewModel.toggleAppSelection(app.packageName, app.appName, selected)
                        },
                        onEditAllowance = { pkg -> navController.navigate(Routes.allowance(pkg)) },
                        onRefreshApps = { viewModel.syncInstalledApps() }
                    )
                }

                composable(MainNavDestination.FOCUS.route) {
                    FocusScreen(
                        activeSession = state.activeFocus,
                        completedBannerSession = state.completedFocusBanner,
                        eligibleApps = state.managedApps,
                        history = state.focusHistory,
                        canEnforceForegroundLock = (state.permissions.canUsePaymentSafeOverlay && state.isMonitorServiceRunning) ||
                            (state.permissions.accessibilityService == com.focuslock.core.common.model.PermissionGrantState.GRANTED && state.isAccessibilityBound),
                        onStartSession = { min, pkgs -> viewModel.startFocusSession(min, pkgs) },
                        onPauseSession = { viewModel.pauseFocusSession() },
                        onResumeSession = { viewModel.resumeFocusSession() },
                        onCancelSession = { viewModel.cancelFocusSession() },
                        onDismissCompletion = { viewModel.dismissFocusCompletion() }
                    )
                }

                composable(MainNavDestination.INSIGHTS.route) {
                    InsightsScreen(
                        state = state.insightsUiState,
                        onOpenPermissions = { navController.navigate(Routes.SECURITY) }
                    )
                }

                composable(MainNavDestination.SETTINGS.route) {
                    SettingsScreen(
                        state = state.settingsUiState,
                        onUpdateResetTime = { h, m -> viewModel.updateResetTime(h, m) },
                        onUpdateThemeMode = { mode -> viewModel.updateThemeMode(mode) },
                        onToggleNotifications = { enabled ->
                            viewModel.toggleNotifications(enabled)
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        },
                        onOpenSecurityCentre = { navController.navigate(Routes.SECURITY) },
                        onOpenPermissions = { navController.navigate(Routes.SECURITY) },
                        onExportData = { viewModel.exportAllData() },
                        onPermanentDeleteAll = { viewModel.permanentlyDeleteAllData() },
                        onSaveRecoveryPasscode = { pin -> viewModel.saveRecoveryPasscode(pin) },
                        onClearRecoveryPasscode = { viewModel.clearRecoveryPasscode() }
                    )
                }

                composable(
                    route = Routes.ALLOWANCE,
                    arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                ) { entry ->
                    val pkg = entry.arguments?.getString("packageName").orEmpty()
                    var args by remember(pkg) { mutableStateOf<AllowanceEditorArgs?>(null) }
                    LaunchedEffect(pkg) {
                        args = viewModel.getAllowanceEditorArgs(pkg)
                    }
                    val loaded = args
                    if (loaded != null) {
                        AllowanceEditorScreen(
                            args = loaded,
                            onSave = { limit, mask, paused, autoRestrict, cooldown ->
                                viewModel.saveAllowance(
                                    packageName = loaded.packageName,
                                    appName = loaded.appName,
                                    limitMinutes = limit,
                                    activeDaysMask = mask,
                                    isPaused = paused,
                                    autoRestrict = autoRestrict,
                                    cooldownMinutes = cooldown,
                                    onSaved = { navController.popBackStack() }
                                )
                            },
                            onRemoveApp = {
                                viewModel.toggleAppSelection(loaded.packageName, loaded.appName, false)
                                navController.popBackStack()
                            },
                            onOpenResetSettings = {
                                navController.navigate(MainNavDestination.SETTINGS.route)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(Routes.SECURITY) {
                    state.securityUiState?.let { secState ->
                        SecurityCentreScreen(
                            state = secState,
                            onOpenUsageAccessSettings = { context.startActivity(viewModel.createUsageAccessIntent()) },
                            onOpenAccessibilitySettings = { context.startActivity(viewModel.createAccessibilityIntent()) },
                            onOpenNotificationSettings = { context.startActivity(viewModel.createNotificationSettingsIntent()) },
                            onOpenAppSystemSettings = { context.startActivity(viewModel.createAppDetailsIntent()) },
                            onReconcileNow = { viewModel.onAppResumed() },
                            onExportData = { viewModel.exportAllData() },
                            onDeleteAllData = { viewModel.permanentlyDeleteAllData() },
                            onBack = { navController.popBackStack() },
                            onResolveRecovery = { viewModel.resolveRecoveryIssues() },
                            onOpenOverlaySettings = { context.startActivity(viewModel.createOverlaySettingsIntent()) }
                        )
                    }
                }

                composable(
                    route = Routes.RESTRICTION_PREVIEW,
                    arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                ) { entry ->
                    val pkg = entry.arguments?.getString("packageName").orEmpty()
                    val model = remember(pkg, state.managedApps, state.settingsUiState.hasRecoveryPasscode) {
                        viewModel.buildRestrictionPreview(pkg)
                    }
                    if (model != null) {
                        RestrictionScreen(
                            model = model,
                            onReturnHome = { navController.popBackStack() },
                            onOpenPermissions = { navController.navigate(Routes.SECURITY) },
                            onOpenSecurityRecovery = { navController.navigate(Routes.SECURITY) },
                            onExecuteDeliberateRecovery = { targetPkg ->
                                viewModel.executeDeliberateRecovery(targetPkg)
                                navController.popBackStack()
                            },
                            onVerifyRecoveryPasscode = { candidate ->
                                viewModel.verifyRecoveryPasscode(candidate)
                            }
                        )
                    }
                }
            }
        }
    }
}
