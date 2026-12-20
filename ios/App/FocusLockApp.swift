import SwiftUI

#if canImport(FamilyControls)
import FamilyControls
#endif

@main
struct FocusLockApp: App {
    @StateObject private var familyControls = FamilyControlsManager()
    @StateObject private var restrictionService = ManagedSettingsRestrictionService()

    var body: some Scene {
        WindowGroup {
            RootTabView()
                .environmentObject(familyControls)
                .environmentObject(restrictionService)
                .preferredColorScheme(.dark)
        }
    }
}

struct RootTabView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager
    @EnvironmentObject private var restrictionService: ManagedSettingsRestrictionService
    @State private var selectedTab: Int = 0
    @State private var showOnboarding: Bool = false

    var body: some View {
        TabView(selection: $selectedTab) {
            HomeView(onOpenApps: { selectedTab = 1 }, onOpenFocus: { selectedTab = 2 })
                .tabItem { Label("Home", systemImage: "house") }
                .tag(0)
            AppSelectionView()
                .tabItem { Label("Apps", systemImage: "square.grid.2x2") }
                .tag(1)
            FocusModeView()
                .tabItem { Label("Focus", systemImage: "scope") }
                .tag(2)
            InsightsView()
                .tabItem { Label("Insights", systemImage: "chart.bar") }
                .tag(3)
            SettingsView()
                .tabItem { Label("Settings", systemImage: "gearshape") }
                .tag(4)
        }
        .tint(FocusLockColors.primaryAccent)
        .onAppear {
            if !familyControls.config.onboardingCompleted {
                showOnboarding = true
            }
        }
        .sheet(isPresented: $showOnboarding) {
            OnboardingView {
                familyControls.config.onboardingCompleted = true
                showOnboarding = false
            }
            .environmentObject(familyControls)
        }
    }
}

struct OnboardingView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager
    let onFinish: () -> Void

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: FocusLockSpacing.section) {
                Text("OWN YOUR ATTENTION.\nLOCK THE DISTRACTIONS.")
                    .font(.system(size: 30, weight: .bold))
                    .foregroundColor(FocusLockColors.primaryText)
                Text("Your time. Your rules. Zero distractions.")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundColor(FocusLockColors.primaryAccent)

                FocusLockCard {
                    Text("Local-first Screen Time Enforcement")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(FocusLockColors.primaryText)
                    Text("FOCUS LOCK stores all allowances and session logs exclusively on-device using Keychain and App Groups. System app shields require Apple FamilyControls authorization.")
                        .font(.system(size: 14))
                        .foregroundColor(FocusLockColors.secondaryText)
                    if familyControls.authState != .approved {
                        FocusLockPrimaryButton("Authorize Screen Time") {
                            Task { await familyControls.requestAuthorization() }
                        }
                    }
                }
                Spacer()
                FocusLockPrimaryButton("Enter FOCUS LOCK", action: onFinish)
            }
            .padding(FocusLockSpacing.horizontalPadding)
            .background(FocusLockColors.mainBackground.ignoresSafeArea())
        }
    }
}

struct HomeView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager
    @EnvironmentObject private var restrictionService: ManagedSettingsRestrictionService
    let onOpenApps: () -> Void
    let onOpenFocus: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: FocusLockSpacing.section) {
                    Text("FOCUS LOCK")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(FocusLockColors.secondaryText)
                    Text("OWN YOUR ATTENTION.")
                        .font(.system(size: 26, weight: .bold))
                        .foregroundColor(FocusLockColors.primaryText)

                    FocusLockCard {
                        Text("DAILY ALLOWANCE & RESET")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(FocusLockColors.secondaryText)
                        Text("\(familyControls.config.dailyAllowanceMinutes)m / day")
                            .font(.system(size: 36, weight: .bold, design: .monospaced))
                            .foregroundColor(FocusLockColors.primaryAccent)
                        Text("Managed selections: \(familyControls.selectedTokensCount) • Resets \(String(format: "%02d:%02d", familyControls.config.resetHour, familyControls.config.resetMinute))")
                            .font(.system(size: 14))
                            .foregroundColor(FocusLockColors.secondaryText)
                        FocusLockPrimaryButton("Manage Apps & Allowances", action: onOpenApps)
                    }

                    FocusLockCard {
                        Text("SCREEN TIME ENTITLEMENT STATUS")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(FocusLockColors.secondaryText)
                        Text(familyControls.authState.rawValue)
                            .font(.system(size: 18, weight: .semibold, design: .monospaced))
                            .foregroundColor(
                                familyControls.authState == .approved
                                    ? FocusLockColors.primaryAccent
                                    : FocusLockColors.warning
                            )
                        Text("Engine state: \(restrictionService.engineState.rawValue)")
                            .font(.system(size: 14))
                            .foregroundColor(FocusLockColors.secondaryText)

                        if familyControls.authState != .approved {
                            FocusLockPrimaryButton("Authorize Screen Time") {
                                Task { await familyControls.requestAuthorization() }
                            }
                        } else {
                            FocusLockPrimaryButton("Open Focus Mode", action: onOpenFocus)
                        }
                    }
                }
                .padding(.horizontal, FocusLockSpacing.horizontalPadding)
                .padding(.vertical, FocusLockSpacing.standard)
            }
            .background(FocusLockColors.mainBackground.ignoresSafeArea())
            .navigationTitle("Home")
        }
    }
}

struct AppSelectionView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager
    @EnvironmentObject private var restrictionService: ManagedSettingsRestrictionService
    @State private var showPicker = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: FocusLockSpacing.standard) {
                    FocusLockCard {
                        Text("Select Applications via FamilyActivityPicker")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundColor(FocusLockColors.primaryText)
                        Text("Apple restricts third-party apps from enumerating installed bundle identifiers directly. Selected tokens: \(familyControls.selectedTokensCount).")
                            .font(.system(size: 14))
                            .foregroundColor(FocusLockColors.secondaryText)
                        FocusLockPrimaryButton("Open FamilyActivityPicker") {
                            showPicker = true
                        }
                    }

                    FocusLockCard {
                        Text("DAILY ALLOWANCE THRESHOLD")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(FocusLockColors.secondaryText)
                        Stepper(
                            "\(familyControls.config.dailyAllowanceMinutes) minutes",
                            value: $familyControls.config.dailyAllowanceMinutes,
                            in: 1...1440,
                            step: 5
                        )
                        .foregroundColor(FocusLockColors.primaryText)

                        FocusLockPrimaryButton("Apply Daily Schedule") {
                            restrictionService.scheduleDailyMonitoring(
                                resetHour: familyControls.config.resetHour,
                                resetMinute: familyControls.config.resetMinute,
                                allowanceMinutes: familyControls.config.dailyAllowanceMinutes,
                                authState: familyControls.authState,
                                manager: familyControls
                            )
                        }
                    }
                }
                .padding(FocusLockSpacing.horizontalPadding)
            }
            .background(FocusLockColors.mainBackground.ignoresSafeArea())
            .navigationTitle("Apps")
            #if canImport(FamilyControls)
            .familyActivityPicker(isPresented: $showPicker, selection: $familyControls.selection)
            #endif
        }
    }
}

struct FocusModeView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager
    @EnvironmentObject private var restrictionService: ManagedSettingsRestrictionService
    @State private var durationMinutes: Int = 25
    @State private var activeSessionId: UUID?
    @State private var sessionEndDate: Date?
    @State private var remainingSeconds: Int = 25 * 60
    @State private var isPaused: Bool = false

    private let ticker = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        NavigationStack {
            VStack(spacing: FocusLockSpacing.section) {
                FocusLockCard {
                    Text("FOCUS SESSION")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(FocusLockColors.secondaryText)
                    Text(formatTimer(activeSessionId != nil ? remainingSeconds : durationMinutes * 60))
                        .font(.system(size: 56, weight: .bold, design: .monospaced))
                        .foregroundColor(FocusLockColors.primaryAccent)
                    Text("Independent of daily app allowances.")
                        .font(.system(size: 14))
                        .foregroundColor(FocusLockColors.secondaryText)

                    if activeSessionId == nil {
                        HStack(spacing: 12) {
                            ForEach([25, 45, 60], id: \.self) { preset in
                                Button("\(preset)m") {
                                    durationMinutes = preset
                                    remainingSeconds = preset * 60
                                }
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(durationMinutes == preset ? FocusLockColors.primaryAccent : FocusLockColors.elevatedSurface)
                                .foregroundColor(durationMinutes == preset ? FocusLockColors.onPrimaryAccent : FocusLockColors.primaryText)
                                .clipShape(RoundedRectangle(cornerRadius: FocusLockSpacing.radiusSmall))
                            }
                        }

                        FocusLockPrimaryButton("Start \(durationMinutes)m Focus") {
                            let id = UUID()
                            activeSessionId = id
                            isPaused = false
                            remainingSeconds = durationMinutes * 60
                            sessionEndDate = Date().addingTimeInterval(TimeInterval(durationMinutes * 60))
                            restrictionService.activateFocusShield(
                                authState: familyControls.authState,
                                manager: familyControls
                            )
                            familyControls.appendFocusHistory(
                                FocusSessionRecord(
                                    id: id,
                                    label: "\(durationMinutes)m Focus Session",
                                    durationMinutes: durationMinutes,
                                    status: "RUNNING"
                                )
                            )
                        }
                    } else {
                        HStack(spacing: 12) {
                            FocusLockPrimaryButton(isPaused ? "Resume" : "Pause") {
                                isPaused.toggle()
                                if !isPaused {
                                    sessionEndDate = Date().addingTimeInterval(TimeInterval(remainingSeconds))
                                }
                            }
                            FocusLockPrimaryButton("End") {
                                endSession(status: "CANCELLED")
                            }
                        }
                    }
                }
                Spacer()
            }
            .padding(FocusLockSpacing.horizontalPadding)
            .background(FocusLockColors.mainBackground.ignoresSafeArea())
            .navigationTitle("Focus")
            .onReceive(ticker) { now in
                guard activeSessionId != nil, !isPaused, let endDate = sessionEndDate else { return }
                let left = Int(ceil(endDate.timeIntervalSince(now)))
                if left <= 0 {
                    endSession(status: "COMPLETED")
                } else {
                    remainingSeconds = left
                }
            }
        }
    }

    private func endSession(status: String) {
        if activeSessionId != nil {
            familyControls.appendFocusHistory(
                FocusSessionRecord(
                    label: "\(durationMinutes)m Focus Session",
                    durationMinutes: durationMinutes,
                    endedAt: Date(),
                    status: status
                )
            )
        }
        activeSessionId = nil
        sessionEndDate = nil
        isPaused = false
        remainingSeconds = durationMinutes * 60
        restrictionService.clearFocusShield()
    }

    private func formatTimer(_ totalSeconds: Int) -> String {
        let clamped = max(0, totalSeconds)
        return String(format: "%02d:%02d", clamped / 60, clamped % 60)
    }
}

struct InsightsView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: FocusLockSpacing.standard) {
                    FocusLockCard {
                        Text("Focus Session History")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundColor(FocusLockColors.primaryText)
                        if familyControls.focusHistory.isEmpty {
                            Text("No focus sessions recorded yet. iOS per-app usage charts require a DeviceActivityReport extension target.")
                                .font(.system(size: 14))
                                .foregroundColor(FocusLockColors.secondaryText)
                        } else {
                            ForEach(familyControls.focusHistory) { item in
                                HStack {
                                    Text(item.label)
                                        .foregroundColor(FocusLockColors.primaryText)
                                    Spacer()
                                    Text(item.status)
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(FocusLockColors.primaryAccent)
                                }
                            }
                        }
                    }
                }
                .padding(FocusLockSpacing.horizontalPadding)
            }
            .background(FocusLockColors.mainBackground.ignoresSafeArea())
            .navigationTitle("Insights")
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject private var familyControls: FamilyControlsManager
    @EnvironmentObject private var restrictionService: ManagedSettingsRestrictionService
    @State private var showRestrictionPreview = false
    @State private var showWipeAlert = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: FocusLockSpacing.standard) {
                    FocusLockCard {
                        Text("DAILY RESET SCHEDULE")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(FocusLockColors.secondaryText)
                        Stepper(
                            "Reset Hour: \(familyControls.config.resetHour):00",
                            value: $familyControls.config.resetHour,
                            in: 0...23
                        )
                        .foregroundColor(FocusLockColors.primaryText)
                    }

                    FocusLockCard {
                        Text("Privacy & Data Governance")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundColor(FocusLockColors.primaryText)
                        Text("Local-first storage using Keychain and App Group containers. No usage history is uploaded.")
                            .font(.system(size: 14))
                            .foregroundColor(FocusLockColors.secondaryText)
                        FocusLockPrimaryButton("Preview Lock Screen") {
                            showRestrictionPreview = true
                        }
                        FocusLockPrimaryButton("Clear All Shields") {
                            restrictionService.clearAllRestrictions()
                        }
                        FocusLockPrimaryButton("Delete All Local Data") {
                            showWipeAlert = true
                        }
                    }
                }
                .padding(FocusLockSpacing.horizontalPadding)
            }
            .background(FocusLockColors.mainBackground.ignoresSafeArea())
            .navigationTitle("Settings")
            .sheet(isPresented: $showRestrictionPreview) {
                RestrictionView(
                    appName: "Selected Apps",
                    reason: familyControls.authState == .approved ? .dailyAllowanceExhausted : .entitlementUnavailable,
                    nextResetText: String(format: "%02d:%02d", familyControls.config.resetHour, familyControls.config.resetMinute),
                    onDismiss: { showRestrictionPreview = false }
                )
            }
            .alert("Delete all local data?", isPresented: $showWipeAlert) {
                Button("Delete Permanently", role: .destructive) {
                    restrictionService.clearAllRestrictions()
                    familyControls.wipeAllLocalData()
                }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("This removes all saved selections, allowances, focus history, and Keychain records from this device.")
            }
        }
    }
}
