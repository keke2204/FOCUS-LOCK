import Foundation

#if canImport(ManagedSettings) && canImport(DeviceActivity) && canImport(FamilyControls)
import ManagedSettings
import DeviceActivity
import FamilyControls
#endif

@MainActor
public final class ManagedSettingsRestrictionService: ObservableObject {
    @Published public private(set) var engineState: RestrictionEngineState = .notConfigured
    @Published public private(set) var lastFailureMessage: String?

    #if canImport(ManagedSettings)
    private let allowanceStore = ManagedSettingsStore(named: ManagedSettingsStore.Name("focuslock.allowance"))
    private let focusStore = ManagedSettingsStore(named: ManagedSettingsStore.Name("focuslock.focus"))
    #endif

    public init() {}

    public func scheduleDailyMonitoring(
        resetHour: Int,
        resetMinute: Int,
        allowanceMinutes: Int,
        authState: FamilyControlsAuthState,
        manager: FamilyControlsManager
    ) {
        guard authState == .approved else {
            engineState = .permissionRequired
            return
        }

        #if canImport(DeviceActivity) && canImport(FamilyControls)
        let selection = manager.selection
        guard !selection.applicationTokens.isEmpty || !selection.categoryTokens.isEmpty else {
            engineState = .notConfigured
            return
        }

        let center = DeviceActivityCenter()
        let start = DateComponents(hour: resetHour, minute: resetMinute)
        let end = DateComponents(hour: (resetHour + 23) % 24, minute: (resetMinute + 59) % 60)
        let schedule = DeviceActivitySchedule(intervalStart: start, intervalEnd: end, repeats: true)
        let event = DeviceActivityEvent(
            applications: selection.applicationTokens,
            categories: selection.categoryTokens,
            threshold: DateComponents(minute: max(1, allowanceMinutes))
        )
        let events: [DeviceActivityEvent.Name: DeviceActivityEvent] = [
            DeviceActivityEvent.Name("focuslock.daily_allowance"): event
        ]

        do {
            center.stopMonitoring([DeviceActivityName("focuslock.daily")])
            try center.startMonitoring(DeviceActivityName("focuslock.daily"), during: schedule, events: events)
            engineState = .monitoring
            lastFailureMessage = nil
        } catch {
            engineState = .restrictionFailed
            lastFailureMessage = error.localizedDescription
        }
        #else
        engineState = .permissionRequired
        #endif
    }

    public func activateFocusShield(authState: FamilyControlsAuthState, manager: FamilyControlsManager) {
        guard authState == .approved else {
            engineState = .permissionRequired
            return
        }
        engineState = .restrictionRequested

        #if canImport(ManagedSettings) && canImport(FamilyControls)
        let selection = manager.selection
        let hasApps = !selection.applicationTokens.isEmpty
        let hasCategories = !selection.categoryTokens.isEmpty
        guard hasApps || hasCategories else {
            engineState = .notConfigured
            lastFailureMessage = "Select at least one app or category via FamilyActivityPicker."
            return
        }

        focusStore.shield.applications = hasApps ? selection.applicationTokens : nil
        focusStore.shield.applicationCategories = hasCategories ? .specific(selection.categoryTokens) : nil
        engineState = .restrictionActive
        lastFailureMessage = nil
        #else
        engineState = .restrictionFailed
        lastFailureMessage = "ManagedSettings framework unavailable in this build environment."
        #endif
    }

    public func clearFocusShield() {
        #if canImport(ManagedSettings)
        focusStore.clearAllSettings()
        #endif
        if engineState == .restrictionActive || engineState == .restrictionRequested {
            engineState = .monitoring
        }
    }

    public func clearAllRestrictions() {
        #if canImport(ManagedSettings)
        allowanceStore.clearAllSettings()
        focusStore.clearAllSettings()
        #endif
        #if canImport(DeviceActivity)
        DeviceActivityCenter().stopMonitoring()
        #endif
        engineState = .notConfigured
    }
}
