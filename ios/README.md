# FOCUS LOCK — Native iOS Implementation (SwiftUI + Screen Time Frameworks)

## Project Generation (macOS + Xcode)

This folder includes XcodeGen configuration (`project.yml`), app/extension `Info.plist` manifests, entitlements (`App/FocusLock.entitlements`), Screen Time extensions (`Extensions/DeviceActivityMonitorExtension.swift`, `Extensions/ShieldConfigurationExtension.swift`), and XCTest coverage (`Tests/FocusLockTests.swift`).

On macOS with Xcode and XcodeGen installed:

```bash
cd ios
xcodegen generate
open FocusLock.xcodeproj
```

## Entitlement & Platform Requirements

This native iOS implementation uses Apple's Screen Time frameworks:
- `FamilyControls` (`AuthorizationCenter`, `FamilyActivityPicker`, `FamilyActivitySelection`)
- `ManagedSettings` (`ManagedSettingsStore`)
- `DeviceActivity` (`DeviceActivityCenter`, `DeviceActivityMonitor`, `DeviceActivitySchedule`, `DeviceActivityEvent`)
- `ManagedSettingsUI` (`ShieldConfigurationDataSource`)
- `Security` (Keychain) and App Groups (`group.com.focuslock.app`)

### Critical Distribution Disclosure
- Distributing an app using `FamilyControls` requires Apple's explicit **Family Controls (Distribution)** entitlement (`com.apple.developer.family-controls`) approved for your Apple Developer Team ID and provisioning profile.
- Without that approved entitlement, system-level `ManagedSettings` application shields cannot be enforced in App Store or TestFlight distribution builds.
- Because this workspace is on Windows without macOS/Xcode, iOS compilation and physical-device testing must be run in Xcode on macOS.
