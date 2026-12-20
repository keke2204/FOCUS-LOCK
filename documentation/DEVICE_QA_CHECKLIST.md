# FOCUS LOCK — Post-Build Device QA Checklist & Release Signing Guide

## 1. Prerequisites: Connecting an Android Device via USB Debugging

No physical device or Android emulator was attached in the build environment (`adb devices` returned empty; no AVD emulator binary installed). Execute these steps on a workstation with the Android SDK platform-tools (`D:\Android\Sdk\platform-tools\adb.exe`):

1. On the Android phone (Android 8.0 / API 26 or newer; recommended Android 13–15 for Restricted Settings testing):
   - Open **Settings → About phone** and tap **Build number** 7 times to enable Developer Options.
   - Open **Settings → System → Developer options** and enable **USB debugging**.
2. Connect the device via USB and accept the **Allow USB debugging** RSA prompt on the phone.
3. Verify the connection:
   ```powershell
   D:\Android\Sdk\platform-tools\adb.exe devices -l
   ```
4. Install the verified debug APK (`17,904,848` bytes, debug-signed):
   ```powershell
   D:\Android\Sdk\platform-tools\adb.exe install -r "D:\FOUCS LOCK\android\app\build\outputs\apk\debug\app-debug.apk"
   ```
   *(If sideloading on Android 13+, open **Settings → Apps → FOCUS LOCK → 3-dot menu → Allow restricted settings** before toggling Accessibility Service or Usage Access if Android disables the switch.)*

---

## 2. Mandatory 19-Point Physical Device QA Checklist

| Step | QA Scenario | Expected Verified Behaviour | Pass / Fail |
| :---: | :--- | :--- | :---: |
| 1 | **Install the debug APK** | `adb install -r` succeeds with `Success`; `FOCUS LOCK` icon appears in launcher. | ☐ |
| 2 | **Launch FOCUS LOCK** | Cold launch displays Precision Minimalism dark background (`#101211`) without white flash and opens Onboarding Step 1. | ☐ |
| 3 | **Complete onboarding** | Step through all 4 steps; verify privacy disclosures and permission explanations appear before opening Android Settings. | ☐ |
| 4 | **Grant Usage Access** | Tap **Open Usage Access Settings**, enable FOCUS LOCK, return to app, verify badge updates to `GRANTED` (no simulated grant). | ☐ |
| 5 | **Configure a selected application** | Select a real distracting app (e.g., Instagram or YouTube) in Onboarding or **Apps** tab; verify selection persists. | ☐ |
| 6 | **Set a short test allowance** | Open the selected app in **Allowance Editor**, set `1m` or `2m` daily allowance with **Automatic restriction** enabled, tap **Save Allowance**, kill and reopen app to verify persistence. | ☐ |
| 7 | **Verify usage monitoring** | Open the target app for ~60s, return to FOCUS LOCK (or let `FocusLockAccessibilityService` refresh), verify **Used Today** and **Remaining** reflect real `UsageStatsManager` time (not a fake timer). | ☐ |
| 8 | **Verify restriction activation** | Exhaust the 1–2m allowance (either mid-session via the 5s foreground monitor or on re-entry). Verify `FocusLockAccessibilityService` is enabled in Android Accessibility Settings and state transitions to `RESTRICTION_ACTIVE` only when bound. | ☐ |
| 9 | **Verify the restriction experience** | Launch the exhausted app: `RestrictionActivity` displays `TIME IS UP.`, next reset time, progress bar, **Leave \<App\>**, and deliberate multi-step recovery (no one-tap bypass). Verify Phone/Dialer & Emergency SOS remain accessible. | ☐ |
| 10 | **Revoke required permissions** | Disable **Usage Access** and/or **Accessibility Service** in Android Settings. Reopen FOCUS LOCK. | ☐ |
| 11 | **Verify recovery messaging** | Verify Home & Security Centre drop `PROTECTED` status and surface `PERMISSION_REQUIRED` / `RESTRICTION_NOT_CONFIRMED` with accurate recovery steps. | ☐ |
| 12 | **Restart the application** | Force-stop or swipe FOCUS LOCK from Recents while an allowance and a Focus session are active; relaunch and verify allowances, recorded usage, and Focus timer (wall-clock elapsed) recover cleanly. | ☐ |
| 13 | **Restart the device** | Reboot the physical phone with permissions granted and a configured allowance/reset schedule. | ☐ |
| 14 | **Verify recovery** | After boot (`BootCompletedReceiver`), confirm `DailyResetWorker` reschedules, allowances remain persisted, and re-enabling/binding Accessibility restores enforcement. | ☐ |
| 15 | **Test daily reset behaviour** | Set daily reset time 2 minutes ahead in **Settings**, wait past the boundary (and test timezone shift), verify remaining allowance restores for the new `dayKey` while Insights retains prior day history. | ☐ |
| 16 | **Test battery impact** | Leave FOCUS LOCK running for 12–24 hours across normal use and Doze; inspect **Settings → Battery → Battery usage** for FOCUS LOCK to confirm negligible idle drain (no continuous wake locks or idle polling). | ☐ |
| 17 | **Test TalkBack accessibility** | Enable TalkBack and `2.0x` font scaling; navigate all 5 tabs, Onboarding, Allowance Editor, Restriction Screen, and Security Centre verifying spoken labels, >=48dp targets, and zero text clipping/overflow. | ☐ |
| 18 | **Test different screen sizes** | Test on a compact phone width (~360dp) and larger/tablet width (~600dp+) in portrait/landscape; verify no horizontal overflow or clipped buttons. | ☐ |
| 19 | **Verify no fake restriction state appears** | With Usage Access granted and Accessibility Service **disabled**, exhaust an allowance: verify state reports `RESTRICTION_REQUESTED` / `PERMISSION_REQUIRED`—**never** `RESTRICTION_ACTIVE`. | ☐ |

---

## 3. Safe Release Signing Workflow (Phase 5)

Current state of `D:\FOUCS LOCK\android\app\build\outputs\apk\release\app-release-unsigned.apk`:
- Verified **unsigned** (`apksigner verify` fails with `Missing META-INF/MANIFEST.MF`).
- Do **not** distribute `app-debug.apk` or `app-release-unsigned.apk` to users or app stores.

### Recommended Release Signing Steps (Local or CI Secret Store)

1. **Generate an upload/release keystore outside the repository** (never inside `D:\FOUCS LOCK`):
   ```powershell
   D:\tools\jdk-21.0.13.1+2\bin\keytool.exe -genkeypair -v `
     -keystore "$env:USERPROFILE\focuslock-release-upload.jks" `
     -alias focuslock_release `
     -keyalg RSA -keysize 4096 -validity 10000
   ```
2. **Supply credentials via environment variables for the current session only** (as configured in `android/app/build.gradle.kts`):
   ```powershell
   $env:FOCUSLOCK_KEYSTORE_PATH = "$env:USERPROFILE\focuslock-release-upload.jks"
   $env:FOCUSLOCK_KEYSTORE_PASSWORD = Read-Host -AsSecureString | ForEach-Object { [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($_)) }
   $env:FOCUSLOCK_KEY_ALIAS = "focuslock_release"
   $env:FOCUSLOCK_KEY_PASSWORD = $env:FOCUSLOCK_KEYSTORE_PASSWORD
   ```
3. **Build signed APK and Play App Bundle (`.aab`)**:
   ```powershell
   Set-Location "D:\FOUCS LOCK\android"
   .\gradlew.bat assembleRelease bundleRelease --no-daemon --max-workers=2
   ```
4. **Verify the v2/v3 APK signature before any internal testing**:
   ```powershell
   D:\Android\Sdk\build-tools\35.0.0\apksigner.bat verify --verbose --print-certs "D:\FOUCS LOCK\android\app\build\outputs\apk\release\app-release.apk"
   ```
5. **Store Play Signing**: Use Google Play App Signing with the `.aab` upload key, keep a hardware/offline backup of the upload keystore, and never commit `.jks` / `.keystore` / `.p12` files or passwords to Git.
