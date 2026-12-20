# FOCUS LOCK — Release Preparation & Store Compliance Checklist

## 1. Release Build Configuration (`android/app/build.gradle.kts`)
- `applicationId`: `com.focuslock.app`
- `minSdk`: `26` (Android 8.0), `targetSdk`: `35` (Android 15), `compileSdk`: `35`
- Release type configured with `isMinifyEnabled = true`, `isShrinkResources = true`, and `proguard-rules.pro` preserving kotlinx-serialization & Room entities.
- Signing config: Release keystore must be supplied out-of-band via CI/local environment variables (never committed to source control).

## 2. Store Compliance & Prominent Permission Disclosures

### Google Play Policy Checklist
- [ ] **Usage Access (`PACKAGE_USAGE_STATS`)**: Prominent in-app disclosure shown in Onboarding & Security Centre before opening `ACTION_USAGE_ACCESS_SETTINGS`.
- [ ] **Accessibility Service (`FocusLockAccessibilityService`)**:
  - `android:canRetrieveWindowContent="false"` verified in `accessibility_service_config.xml`.
  - Prominent disclosure explains that only foreground window package transitions are observed—never screen text, keystrokes, or personal content.
  - Required Google Play Accessibility API declaration form completed prior to store submission.
- [ ] **Query All Packages (`QUERY_ALL_PACKAGES`)**: Justified in Play Console declaration for user-facing distracting application selection.
- [ ] **Zero Network Access**: `INTERNET` permission is intentionally omitted from `AndroidManifest.xml`, enforcing offline local-first privacy at the OS sandbox level.
- [ ] **No Fake Security / Enforcement Claims**: UI explicitly distinguishes `RESTRICTION_REQUESTED` vs `RESTRICTION_ACTIVE` and documents Android OEM/settings limitations.

## 3. Physical Device Testing Checklist (Pre-Release Sign-Off)
- [ ] Pixel / Stock Android (API 33–35): Usage Access grant/revoke, Accessibility Service bind/unbind, Instagram 10m allowance exhaustion -> `RestrictionActivity` launch.
- [ ] Samsung One UI / Xiaomi HyperOS / OEM Battery Optimization: Verify `DailyResetWorker` & `BootCompletedReceiver` recovery after reboot and Doze.
- [ ] TalkBack & Dynamic Font Scaling (`1.0x`, `1.5x`, `2.0x`): Verify no text clipping, horizontal overflow, or unreachable buttons across all 10 screens.
- [ ] Reduced Motion enabled in Developer Options / Accessibility: Verify animations collapse cleanly.
- [ ] Offline Airplane Mode: Verify all features (monitoring, allowances, focus sessions, insights, export, deletion) operate without network connectivity.
- [ ] Emergency Access Check: Verify Phone/Dialer and Emergency SOS remain accessible even when distracting apps are restricted.
