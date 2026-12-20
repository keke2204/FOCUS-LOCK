<<<<<<< HEAD
# FOCUS LOCK

**Your time. Your rules. Zero distractions.**

FOCUS LOCK is a local-first, privacy-preserving digital wellbeing and distraction-control mobile application.

## Repository Layout

- `android/`: Production-oriented native Android implementation (Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Android Keystore, `UsageStatsManager`, `AccessibilityService`).
- `ios/`: Native SwiftUI + Apple Screen Time implementation (`FamilyControls`, `ManagedSettings`, `DeviceActivity`, `ManagedSettingsUI` extensions) with XcodeGen `project.yml`.
- `documentation/`: Architecture, Security, Privacy, UI Guidelines, Test Plan, and Release Checklist.

## Android Build & Test Commands

With JDK 21 and Android SDK configured (`android/local.properties`):

```powershell
cd android
.\gradlew.bat testDebugUnitTest :core:common:test
.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleRelease
```

### Release Signing

`android/app/build.gradle.kts` reads release signing credentials from environment variables when present (never committed to source control):

- `FOCUSLOCK_KEYSTORE_PATH`
- `FOCUSLOCK_KEYSTORE_PASSWORD`
- `FOCUSLOCK_KEY_ALIAS`
- `FOCUSLOCK_KEY_PASSWORD`

## Honest Platform & QA Notes

- **Android**: Unit tests, Robolectric UI tests, Lint, and R8 release packaging are verified locally on Windows. Physical-device QA items in `documentation/RELEASE_CHECKLIST.md` require an actual Android device.
- **iOS**: Authored on Windows; generating `FocusLock.xcodeproj` (`xcodegen generate`), building, and testing require macOS/Xcode and Apple's approved `com.apple.developer.family-controls` entitlement.
=======
# FOCUS-LOCK
FOCUS LOCK – A smart digital wellbeing and productivity app that helps users stay focused by limiting distracting apps, enforcing daily usage limits, and creating a distraction-free digital environment, built with privacy, precision, and productivity in mind.
>>>>>>> 201add0a5fe6f0232ef9a6b8aa8f54c8e6f5a45a
