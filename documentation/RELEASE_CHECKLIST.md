# FOCUS LOCK — Release Preparation & Store Compliance Checklist

## 1. Release Build Configuration (`android/app/build.gradle.kts`)
- `applicationId`: `com.focuslock.app`
- `minSdk`: `26` (Android 8.0), `targetSdk`: `35` (Android 15), `compileSdk`: `35`
- Release type configured with `isMinifyEnabled = true`, `isShrinkResources = true`, and `proguard-rules.pro` preserving kotlinx-serialization & Room entities.
- Signing config: Release keystore must be supplied out-of-band via CI/local environment variables (never committed to source control).

## 2. Store Compliance & Prominent Permission Disclosures

### Google Play Policy Checklist
- [ ] **Usage Access (`PACKAGE_USAGE_STATS`)**: Prominent in-app disclosure shown in Onboarding & Security Centre before opening `ACTION_USAGE_ACCESS_SETTINGS`.
- [ ] **AccessibilityService implementation:** The class and XML config exist in source, but the current Android manifest does not register the service. It is not active. Do not claim it is enabled or submit an Accessibility API declaration for this build. If the service is intentionally enabled in a future release, complete the disclosure, manifest/config review, Play declaration, and dedicated device tests before release.
- [ ] **Query All Packages (`QUERY_ALL_PACKAGES`)**: Justified in Play Console declaration for user-facing distracting application selection.
- [ ] **Zero Network Access**: `INTERNET` permission is intentionally omitted from `AndroidManifest.xml`, enforcing offline local-first privacy at the OS sandbox level.
- [ ] **No Fake Security / Enforcement Claims**: UI explicitly distinguishes `RESTRICTION_REQUESTED` vs `RESTRICTION_ACTIVE` and documents Android OEM/settings limitations.

## 3. Physical Device Testing Checklist (Pre-Release Sign-Off)
- [ ] Pixel / Stock Android (API 33–35): Usage Access and overlay permission grant/revoke, foreground monitor service lifecycle, Instagram 10m allowance exhaustion -> `RestrictionActivity` launch.
- [ ] Samsung One UI / Xiaomi HyperOS / OEM Battery Optimization: Verify `DailyResetWorker` & `BootCompletedReceiver` recovery after reboot and Doze.
- [ ] TalkBack & Dynamic Font Scaling (`1.0x`, `1.5x`, `2.0x`): Verify no text clipping, horizontal overflow, or unreachable buttons across all 10 screens.
- [ ] Reduced Motion enabled in Developer Options / Accessibility: Verify animations collapse cleanly.
- [ ] Offline Airplane Mode: Verify all features (monitoring, allowances, focus sessions, insights, export, deletion) operate without network connectivity.
- [ ] Emergency Access Check: Verify Phone/Dialer and Emergency SOS remain accessible even when distracting apps are restricted.
