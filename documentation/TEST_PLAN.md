# FOCUS LOCK — Test Plan & Verification Matrix

## 1. Automated Verification Strategy

All core domain engines, calculations, state machines, Room DAOs/migrations, and Compose UI components must have automated test coverage before release:
- **Unit Tests (`testDebugUnitTest`)**: Pure Kotlin / JUnit 4 + Kotlin Coroutines Test + Turbine/Truth covering allowance math, usage event pairing & deduplication, daily reset boundaries, timezone/DST transitions, focus session lifecycle, restriction 8-state machine transitions, input validation, and JSON export serialization.
- **Database & Integration Tests (`testDebugUnitTest` with Robolectric or `connectedDebugAndroidTest`)**: Room DAO CRUD, transaction atomicity, duplicate usage record prevention, Schema migrations, and Keystore/preferences fallback behavior.
- **Compose UI & Accessibility Tests**: Semantics, screen labels, touch target sizing, and non-overflow checks across compact/regular viewports and large font scales.
- **Static Analysis & Lint**: `./gradlew lintDebug`, Kotlin compiler warnings, and Android Lint accessibility/security checks.

## 2. Mandatory Scenarios (31-Point Acceptance Checklist)

| # | Scenario | Verification Type | Target Component |
| :---: | :--- | :--- | :--- |
| 1 | Select Instagram | UI / Repository Test | `AppSelectionRepository`, `AppSelectionScreen` |
| 2 | Set a 10-minute daily allowance | Unit / UI Test | `AllowanceRepository`, `AllowanceEditorScreen` |
| 3 | Save the allowance | Integration / Room Test | `DailyAllowanceDao` |
| 4 | Reopen the application | Integration / Lifecycle | `HomeViewModel`, Room persistence |
| 5 | Confirm configuration persists | Room / Unit Test | `DailyAllowanceDao` |
| 6 | Collect supported actual usage | Unit / Device Test | `UsageStatsMonitor` (`UsageStatsManager.queryEvents`) |
| 7 | Verify usage aggregation | Unit Test | `UsageEventAggregator` (deduplication, overlapping events) |
| 8 | Verify remaining allowance | Unit Test | `AllowanceCalculator` (`max(0, limit - consumed)`) |
| 9 | Reach the configured limit | Unit Test | `AllowanceEvaluator` (`LIMIT_REACHED`) |
| 10 | Request restriction activation | Unit Test | `RestrictionStateMachine` (`RESTRICTION_REQUESTED`) |
| 11 | Verify enforcement state where supported | Unit / Device Test | `EnforcementVerifier` (`RESTRICTION_ACTIVE` only if Accessibility service enabled) |
| 12 | Display correct restriction screen | UI / Device Test | `RestrictionScreen` (States A–G) |
| 13 | Restart the application | Integration Test | `AppStateReconciler` |
| 14 | Restart the device | Device Test (`BOOT_COMPLETED`) | `BootCompletedReceiver` + `ResetWorker` |
| 15 | Revoke Usage Access | Unit / Device Test | `PermissionStatusMonitor` -> `PERMISSION_REQUIRED` |
| 16 | Verify permission recovery | UI / Device Test | `PermissionEducationScreen` + state reconciliation |
| 17 | Change the reset time | Unit / UI Test | `ResetScheduleCalculator` |
| 18 | Cross the reset boundary | Unit Test | `ResetScheduleCalculator` + `DailyPeriodResolver` |
| 19 | Change time zones (and DST) | Unit Test | `DailyPeriodResolver` with `ZoneId` transitions |
| 20 | Change selected applications | Integration Test | `SelectedApplicationDao` + `RestrictionEngine` |
| 21 | Start a focus session | Unit / UI Test | `FocusSessionManager` |
| 22 | Interrupt the focus session | Unit Test | `FocusSessionManager` (`INTERRUPTED` / wall-clock recovery) |
| 23 | Recover the session | Unit Test | `FocusSessionManager.reconcileOnRestart()` |
| 24 | Complete the focus session | Unit Test | `FocusSessionManager` (`COMPLETED`) |
| 25 | Verify daily allowance remains unchanged | Unit Test | `AllowanceInvariantTest` (Focus completion never restores allowance) |
| 26 | Test without internet (offline) | Integration / Device Test | No network permissions / offline operation |
| 27 | Export stored information | Unit / Integration Test | `LocalDataExporter` JSON round-trip |
| 28 | Delete local data | Integration Test | `LocalDataWiper` clears all tables & prefs |
| 29 | Test database migrations | Room Migration Test | `MigrationTestHelper` / schema validation |
| 30 | Verify error recovery | Unit / UI Test | `RECOVERY_REQUIRED` state & user recovery flow |
| 31 | Confirm no fake restriction state appears | Unit Test | `RestrictionStateMachineTest` (never emits `RESTRICTION_ACTIVE` unverified) |
