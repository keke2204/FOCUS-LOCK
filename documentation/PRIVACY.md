# FOCUS LOCK — Privacy Commitment & Policy

## 1. Local-First Data Storage

FOCUS LOCK operates **100% locally on your device**:
- Your selected applications, daily allowances, recorded usage durations, focus session history, and reset schedules are stored solely in the app's private SQLite (Room) database and encrypted local preferences on your device.
- FOCUS LOCK **does not** create user accounts, **does not** upload your application usage history to any server, and **does not** include third-party analytics or advertising SDKs.
- Core features (usage monitoring, allowance enforcement, focus sessions, insights, data export, and permanent deletion) work completely offline.

## 2. Permissions Used & Why

| Permission | Purpose | When Requested |
| :--- | :--- | :--- |
| **Usage Access (`PACKAGE_USAGE_STATS`)** | Reads actual foreground session durations for apps you configure so remaining allowances and Insights reflect real device usage. | Only after clear in-app explanation during onboarding or from Security Centre / Settings. |
| **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)** | Primary payment-safe enforcement permission. Lets FOCUS LOCK display the lock screen over restricted apps without enabling an Accessibility Service, keeping Google Pay and UPI apps working normally. | Only after clear in-app explanation during onboarding or from Security Centre. |
| **Foreground Service (`FOREGROUND_SERVICE_SPECIAL_USE`)** | Runs the local payment-safe guard only while active app allowances or focus sessions exist (paused while screen is off). | Automatic when active protections & Usage/Overlay permissions are enabled. |
| **Accessibility Service (`FocusLockAccessibilityService`, Optional)** | Optional legacy foreground detector (`canRetrieveWindowContent="false"`). Not required when Display Over Other Apps is enabled; left off by default for UPI/payment compatibility. | Optional opt-in only. |
| **Query All Packages (`QUERY_ALL_PACKAGES`)** | Lists launchable installed user applications so you can select which distracting apps to manage. | Manifest declaration for app picker functionality; package list is never transmitted off-device. |
| **Post Notifications (`POST_NOTIFICATIONS`, Android 13+)** | Notifies you of active focus sessions, approaching allowances, daily resets, and the persistent guard indicator. | Optional; requested only when enabling notifications/focus alerts. |
| **Receive Boot Completed (`RECEIVE_BOOT_COMPLETED`)** | Reconciles restriction states, focus session recovery, and reset schedules after device restart. | Automatic OS broadcast; no background tracking. |

## 3. User Control: Export & Permanent Deletion

- **Data Export**: From **Settings** or **Security Centre**, you can export your entire local FOCUS LOCK dataset (selected apps, allowances, recorded usage, focus sessions, reset config) as a human-readable JSON file via the Android system share/save sheet.
- **Permanent Data Deletion**: From **Settings** or **Security Centre**, you can permanently wipe all Room database tables, encrypted preferences, and exported temporary files after explicit confirmation.

## 4. Honest Privacy Disclosures

- No software can guarantee absolute immunity against physical device compromise, rooted OS environments, or user-initiated permission changes.
- FOCUS LOCK never claims to read or block encrypted message contents, calls, or unrelated system telemetry.
