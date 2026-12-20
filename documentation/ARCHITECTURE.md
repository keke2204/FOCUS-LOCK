# FOCUS LOCK — Architecture Specification

## 1. Architectural Overview

FOCUS LOCK is a **local-first**, privacy-preserving digital wellbeing and distraction-control mobile application.

- **Primary Target**: Native Android (Kotlin, Jetpack Compose, Material 3, MVVM + Clean Domain/Repository layers, Room, WorkManager, Android Keystore, `UsageStatsManager`).
- **Secondary Target**: Native iOS (Swift, SwiftUI, `FamilyControls`, `FamilyActivityPicker`, `ManagedSettings`, `DeviceActivity`, Keychain, App Groups — subject to Apple Family Controls distribution entitlement).

No backend server, cloud account, or telemetry service is used. All configuration, usage records, focus sessions, and restriction states reside exclusively on-device.

## 2. Android Modular Structure

```text
android/
  app/                              # Main Android application, DI container, Navigation, MainActivity
  core/
    common/                         # Time/timezone helpers, Result types, Formatters, Dispatchers
    design-system/                  # Precision Minimalism theme, tokens, typography, reusable components
    database/                       # Room database, DAOs, Entities, Migrations, TypeConverters
    security/                       # Android Keystore AES-GCM wrapper, secure prefs, export/wipe
  enforcement/
    usage-monitor/                  # UsageStatsManager + UsageEvents aggregator, deduplication, delayed-event reconciliation
    restriction-engine/             # Explicit 8-state machine, AccessibilityService / overlay / shield integration
    reset-scheduler/                # Daily reset calculator, WorkManager periodic/one-shot tasks, BootReceiver
  feature/
    onboarding/                     # Splash, Onboarding, Permission education, Initial app selection
    home/                           # Home dashboard (remaining allowance hero, active restrictions, quick focus)
    app-selection/                  # Installed eligible app discovery, search, toggle selection
    allowance/                      # Per-app daily allowance, weekdays, schedules, recovery config
    focus/                          # Independent Focus Mode presets/custom timer, app selection, completion
    restriction/                    # Honest restriction / lock screen covering all 7 states (A–G)
    insights/                       # Real recorded daily/weekly analytics, adherence, estimated time saved
    settings/                       # Preferences, reset schedule, export, permanent wipe, about
    security/                       # Security centre, live permission checks, privacy & storage audit
```

## 3. Core Engines & State Models

### 3.1 Usage Monitoring Engine (`enforcement/usage-monitor`)
- Queries `UsageStatsManager.queryEvents(beginTime, endTime)` over well-defined daily periods computed from the user's configured daily reset hour/minute and current `ZoneId`.
- Pairs `ACTIVITY_RESUMED` and `ACTIVITY_PAUSED` (and handles `ACTIVITY_STOPPED` / missing pause events conservatively) per package name.
- **Deduplication**: Usage intervals are keyed by `(packageName, dayKey, intervalStartEpochMs)` or watermarked per-day aggregation so repeated polling, process restarts, and delayed OS events never double-count usage.
- **Honest Availability**: When `PACKAGE_USAGE_STATS` is not granted, the engine emits `UsageMonitorStatus.PermissionMissing` and returns zero fabricated usage.

### 3.2 Daily Allowance Engine
- Evaluates `DailyAllowance` configurations (daily limit minutes, active weekdays, enabled/paused state) against aggregated `UsageRecord`s for the current reset period (`dayKey`).
- Computes `consumedSeconds`, `remainingSeconds`, and whether the limit is exhausted.
- Completely isolated from Focus Session timers: completing or cancelling a Focus Session never restores or modifies consumed daily allowance seconds.

### 3.3 Restriction Engine (`enforcement/restriction-engine`)
Explicit 8-state model per managed package:
1. `NOT_CONFIGURED`: App is not actively limited (unselected, paused, or inactive weekday).
2. `MONITORING`: App has an active allowance and remaining time > 0.
3. `LIMIT_REACHED`: Consumed usage >= configured daily allowance (or app is selected in an active Focus Session).
4. `RESTRICTION_REQUESTED`: Engine has requested platform enforcement; awaiting confirmation.
5. `RESTRICTION_ACTIVE`: Platform enforcement mechanism (e.g., active Accessibility foreground monitor + blocking Activity) is verified as running and enabled.
6. `RESTRICTION_FAILED`: Enforcement could not be activated (e.g., overlay/accessibility denied or launch failed).
7. `PERMISSION_REQUIRED`: Usage Access or required enforcement permission is missing or revoked.
8. `RECOVERY_REQUIRED`: Persistent state mismatch, clock rollback anomaly, or DB recovery requires user review.

**Honesty invariant**: `RESTRICTION_ACTIVE` is only emitted when the enforcement service/accessibility component is verifiably enabled in system settings and actively running.

### 3.4 Focus Session Engine
- Independent timer lifecycle (`IDLE`, `RUNNING`, `PAUSED`, `INTERRUPTED`, `COMPLETED`, `CANCELLED`).
- Persists `startedAtEpochMs`, `targetDurationSeconds`, `pausedRemainingSeconds`, `selectedPackages`, and `status` in Room.
- Recovers elapsed time after process or device restart using wall-clock timestamps (`System.currentTimeMillis()`) rather than relying solely on in-memory coroutine ticks.

### 3.5 Reset Scheduler (`enforcement/reset-scheduler`)
- Computes exact next reset `ZonedDateTime` using `ZoneId.systemDefault()`, handling DST transitions and timezone shifts safely.
- Uses `WorkManager` scheduled jobs plus on-resume / foreground reconciliation so missed background windows (due to Doze, OEM battery savers, or device power-off) are immediately reconciled when the app or worker runs.

## 4. Platform Capabilities & Honest Limitations

### Android
- **Usage Monitoring**: Uses standard `UsageStatsManager` (`PACKAGE_USAGE_STATS` special app access). OEM battery optimization or delayed OS event flushing can introduce short reporting lag.
- **Restriction Enforcement**: Uses a transparent, user-consented `AccessibilityService` (`FocusLockAccessibilityService`) solely to detect foreground package transitions for user-configured restricted apps and launch `RestrictionActivity` (`singleTask` / full-screen block screen). Requires explicit user consent and Google Play prominent disclosure if distributed on Play Store.
- **Known Android Limitations**:
  - A standard non-device-owner third-party app cannot prevent force-stop from System Settings, uninstallation (unless user enables optional non-bypassable settings or outside standard consumer app scope), or permission revocation in Android Settings.
  - `WorkManager` provides best-effort scheduling, not hard real-time execution.
  - Incoming phone calls and emergency diallers (`com.android.dialer`, system emergency UI) are never blocked.
  - Universal notification suppression across arbitrary apps is not promised unless Notification Listener access is separately granted and scoped.

### iOS (Planned / Separate Native Implementation in `ios/`)
- Uses `FamilyControls`, `FamilyActivityPicker`, `ManagedSettings`, and `DeviceActivity`.
- Requires Apple's `com.apple.developer.family-controls` entitlement for distribution; without the approved entitlement on a provisioning profile, system-level `ManagedSettings` shields cannot be enforced in production App Store builds.
