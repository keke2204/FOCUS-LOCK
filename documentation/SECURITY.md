# FOCUS LOCK — Security Architecture

## 1. Security Model & Principles

FOCUS LOCK is designed as a **local-first, offline-capable** application with minimal attack surface:
- **Zero Backend / Zero Cloud Accounts**: No user credentials, tokens, or usage telemetry are transmitted to external servers.
- **No Hardcoded Secrets**: No API keys, encryption keys, or credentials exist in source code or build configuration.
- **No Sensitive Data in Logs**: Production builds (`isMinifyEnabled = true`) strip debug logs; debug helpers never log package usage histories, recovery codes, or exported JSON payloads.

## 2. Cryptographic & Keystore Controls (`core/security`)

- **Android Keystore (`KeyStore("AndroidKeyStore")`)**:
  - Generates and stores a non-exportable AES-256-GCM master key (`focus_lock_master_key_v1`) inside hardware-backed Keystore where supported by the device TEE/StrongBox.
  - Sensitive security preferences (such as recovery cooldown timestamps, lock pin/passphrase hash if configured, and integrity metadata) are encrypted using AES-256-GCM with per-encryption random 96-bit IVs and authenticated via AES-GCM's 128-bit authentication tag.
- **Input Validation**:
  - Daily allowance limits are strictly bounded (`1` to `1440` minutes).
  - Focus session durations are strictly bounded (`1` to `480` minutes).
  - Reset times are validated (`hour: 0..23`, `minute: 0..59`).
  - Exported JSON and user-entered package filters are sanitized before persistence or file creation.

## 3. Android Component & Permission Hardening

- **Exported Components**:
  - `MainActivity` is the exported launcher activity. `BootCompletedReceiver`, `FocusLockMonitorService`, `RestrictionActivity`, and `FileProvider` are non-exported.
  - The repository contains a `FocusLockAccessibilityService` class and XML config, but the current app manifest does not declare the service. It is not active in this version and must not be described as enabled.
  - `RestrictionActivity` is `exported="false"` and launched exclusively by internal enforcement components.
  - `FileProvider` for data export uses scoped `cacheDir/exports/` paths with `grantUriPermissions="true"` and `exported="false"`.
- **Backup & Data Extraction**:
  - `android:allowBackup="false"` and strict `dataExtractionRules` prevent unencrypted cloud or ADB backup of usage records and security preferences.

## 4. Honest Limitations & Threat Model

- **Not Tamper-Proof Against Device Owner / Root / OS Settings**:
  - A standard consumer app on unprivileged Android cannot block a user from opening Android System Settings to force-stop the app, revoke Usage Access or overlay permission, force-stop the app, or uninstall FOCUS LOCK.
  - When a permission is revoked or enforcement stops, FOCUS LOCK transitions honestly to `PERMISSION_REQUIRED` or `RECOVERY_REQUIRED` instead of falsely claiming protection is active.
- **Emergency Access Priority**:
  - System Phone/Dialer, Emergency SOS, and system UI packages are never restricted by FOCUS LOCK.

## 5. Verification Status

- Security controls are designed into `core/security` and `AndroidManifest.xml`; live device penetration/backup verification must be executed on a physical Android device or emulator during QA. The repository's CI workflow runs automated build, unit-test, and lint tasks; it is not a penetration test.
