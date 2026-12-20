import Foundation

#if canImport(DeviceActivity) && canImport(ManagedSettings) && canImport(FamilyControls)
import DeviceActivity
import ManagedSettings
import FamilyControls

public final class FocusLockDeviceActivityMonitor: DeviceActivityMonitor {
    private let allowanceStore = ManagedSettingsStore(named: ManagedSettingsStore.Name("focuslock.allowance"))
    private let appGroupDefaults = UserDefaults(suiteName: "group.com.focuslock.app")

    public override func intervalDidStart(for activity: DeviceActivityName) {
        super.intervalDidStart(for: activity)
        if activity.rawValue == "focuslock.daily" {
            allowanceStore.clearAllSettings()
        }
    }

    public override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        if activity.rawValue == "focuslock.daily" {
            allowanceStore.clearAllSettings()
        }
    }

    public override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        guard event.rawValue == "focuslock.daily_allowance",
              let data = appGroupDefaults?.data(forKey: "focuslock.family_activity_selection_v1"),
              let selection = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) else {
            return
        }
        if !selection.applicationTokens.isEmpty {
            allowanceStore.shield.applications = selection.applicationTokens
        }
        if !selection.categoryTokens.isEmpty {
            allowanceStore.shield.applicationCategories = .specific(selection.categoryTokens)
        }
    }
}
#endif
