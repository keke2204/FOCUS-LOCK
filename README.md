# FOCUS LOCK

**Your time. Your rules. Zero distractions.**

FOCUS LOCK is a local-first Android digital-wellbeing app designed to help people manage distracting-app usage, daily allowances, and focus sessions while keeping personal usage data on the device.

## Repository

- **android/** — Native Android application built with Kotlin, Jetpack Compose, Room, WorkManager, Android Keystore, UsageStatsManager, and a foreground monitoring service.
- **ios/** — iOS project source and assets. Building and signing require macOS, Xcode, and the applicable Apple entitlements.
- **design/brand/** — Brand and interface assets.
- **playstore-assets/** — Store listing assets.
- **documentation/** — Architecture, security, privacy, testing, and release notes.

## Android requirements

- JDK 21 (the project compiles Java and Kotlin to JVM 21).
- Android SDK Platform 35 and the Android SDK build tools installed.
- Windows: use PowerShell and the checked-in Gradle wrapper. macOS/Linux: use the checked-in `gradlew` script.

## Build and test

From the repository root:

```powershell
cd android
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

On macOS/Linux, replace `gradlew.bat` with `./gradlew`.

The GitHub Actions workflow runs unit tests, Android Lint, and debug/release assembly on pushes and pull requests. A green workflow means those CI tasks passed; it does not replace physical-device testing.

## Android permissions and enforcement

FOCUS LOCK uses Android Usage Access and the special-use foreground monitor/overlay flow described in the app. Android may restrict background behaviour differently across manufacturers and OS versions. Users must grant the relevant permissions explicitly. Emergency and system apps are exempted by the enforcement logic.

The repository contains an AccessibilityService implementation and its XML configuration, but the current app manifest does not register that service. It is not part of the active enforcement path in this version.

## Privacy and security

- Usage and configuration data are designed to remain local to the device.
- The Android manifest does not request the INTERNET permission.
- Release signing credentials must be supplied outside source control; never commit keystores, passwords, API tokens, or local.properties.
- Review SECURITY.md and the release checklist before distributing builds.

## Release signing

The Android release build can be assembled unsigned for CI. To sign a release locally, configure the FOCUSLOCK_KEYSTORE_PATH, FOCUSLOCK_KEYSTORE_PASSWORD, FOCUSLOCK_KEY_ALIAS, and FOCUSLOCK_KEY_PASSWORD environment variables. Keep the keystore and values private.

## Platform notes

- **Android:** CI checks compilation, unit tests, lint, and APK assembly. Usage monitoring, overlays, reboot recovery, battery optimisation, and OEM-specific behaviour still require testing on physical devices.
- **iOS:** Xcode project generation, compilation, simulator/device testing, signing, and Screen Time entitlement validation require macOS with Xcode and Apple's approved entitlements.

## Project documentation

- documentation/SECURITY.md
- documentation/TEST_PLAN.md
- documentation/RELEASE_CHECKLIST.md

## Status

This repository is under active development. Do not treat the project as production-certified until the automated checks pass and the physical-device release checklist is completed.