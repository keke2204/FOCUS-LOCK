import Foundation
import Security

#if canImport(FamilyControls)
import FamilyControls
#endif

public enum RestrictionEngineState: String, Codable {
    case notConfigured = "NOT_CONFIGURED"
    case monitoring = "MONITORING"
    case limitReached = "LIMIT_REACHED"
    case restrictionRequested = "RESTRICTION_REQUESTED"
    case restrictionActive = "RESTRICTION_ACTIVE"
    case restrictionFailed = "RESTRICTION_FAILED"
    case permissionRequired = "PERMISSION_REQUIRED"
    case recoveryRequired = "RECOVERY_REQUIRED"
}

public enum FamilyControlsAuthState: String {
    case notDetermined = "NOT_DETERMINED"
    case approved = "APPROVED"
    case denied = "DENIED"
    case entitlementUnavailable = "ENTITLEMENT_UNAVAILABLE"
}

public struct SharedFocusLockConfig: Codable {
    public var dailyAllowanceMinutes: Int
    public var resetHour: Int
    public var resetMinute: Int
    public var onboardingCompleted: Bool

    public init(
        dailyAllowanceMinutes: Int = 30,
        resetHour: Int = 0,
        resetMinute: Int = 0,
        onboardingCompleted: Bool = false
    ) {
        self.dailyAllowanceMinutes = dailyAllowanceMinutes
        self.resetHour = resetHour
        self.resetMinute = resetMinute
        self.onboardingCompleted = onboardingCompleted
    }
}

public struct FocusSessionRecord: Codable, Identifiable {
    public let id: UUID
    public let label: String
    public let durationMinutes: Int
    public let startedAt: Date
    public var endedAt: Date?
    public var status: String

    public init(
        id: UUID = UUID(),
        label: String,
        durationMinutes: Int,
        startedAt: Date = Date(),
        endedAt: Date? = nil,
        status: String = "RUNNING"
    ) {
        self.id = id
        self.label = label
        self.durationMinutes = durationMinutes
        self.startedAt = startedAt
        self.endedAt = endedAt
        self.status = status
    }
}

@MainActor
public final class FamilyControlsManager: ObservableObject {
    public static let appGroupId = "group.com.focuslock.app"
    private static let selectionStorageKey = "focuslock.family_activity_selection_v1"
    private static let configStorageKey = "focuslock.shared_config_v1"
    private static let focusHistoryKey = "focuslock.focus_history_v1"

    @Published public private(set) var authState: FamilyControlsAuthState = .notDetermined
    @Published public private(set) var lastError: String?
    @Published public var config: SharedFocusLockConfig {
        didSet { saveConfig() }
    }
    @Published public private(set) var focusHistory: [FocusSessionRecord] = []

    #if canImport(FamilyControls)
    @Published public var selection = FamilyActivitySelection() {
        didSet { persistSelection() }
    }
    #endif

    private let appGroupDefaults = UserDefaults(suiteName: FamilyControlsManager.appGroupId)

    public init() {
        if let data = appGroupDefaults?.data(forKey: Self.configStorageKey),
           let decoded = try? JSONDecoder().decode(SharedFocusLockConfig.self, from: data) {
            self.config = decoded
        } else {
            self.config = SharedFocusLockConfig()
        }
        if let histData = appGroupDefaults?.data(forKey: Self.focusHistoryKey),
           let decodedHist = try? JSONDecoder().decode([FocusSessionRecord].self, from: histData) {
            self.focusHistory = decodedHist
        }
        #if canImport(FamilyControls)
        if let selData = appGroupDefaults?.data(forKey: Self.selectionStorageKey),
           let decodedSel = try? JSONDecoder().decode(FamilyActivitySelection.self, from: selData) {
            self.selection = decodedSel
        }
        #endif
        refreshAuthorizationStatus()
    }

    public var selectedTokensCount: Int {
        #if canImport(FamilyControls)
        return selection.applicationTokens.count + selection.categoryTokens.count
        #else
        return 0
        #endif
    }

    public func refreshAuthorizationStatus() {
        #if canImport(FamilyControls)
        switch AuthorizationCenter.shared.authorizationStatus {
        case .approved:
            authState = .approved
        case .denied:
            authState = .denied
        case .notDetermined:
            authState = .notDetermined
        @unknown default:
            authState = .notDetermined
        }
        #else
        authState = .entitlementUnavailable
        #endif
    }

    public func requestAuthorization() async {
        #if canImport(FamilyControls)
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
            lastError = nil
            refreshAuthorizationStatus()
        } catch {
            lastError = error.localizedDescription
            authState = .entitlementUnavailable
        }
        #else
        authState = .entitlementUnavailable
        lastError = "FamilyControls framework unavailable in this build environment."
        #endif
    }

    public func appendFocusHistory(_ record: FocusSessionRecord) {
        focusHistory.insert(record, at: 0)
        if focusHistory.count > 25 {
            focusHistory = Array(focusHistory.prefix(25))
        }
        if let data = try? JSONEncoder().encode(focusHistory) {
            appGroupDefaults?.set(data, forKey: Self.focusHistoryKey)
        }
    }

    public func wipeAllLocalData() {
        config = SharedFocusLockConfig()
        focusHistory = []
        #if canImport(FamilyControls)
        selection = FamilyActivitySelection()
        #endif
        appGroupDefaults?.removeObject(forKey: Self.selectionStorageKey)
        appGroupDefaults?.removeObject(forKey: Self.configStorageKey)
        appGroupDefaults?.removeObject(forKey: Self.focusHistoryKey)
        KeychainStorage().delete(forKey: "recovery_passcode")
    }

    private func saveConfig() {
        if let data = try? JSONEncoder().encode(config) {
            appGroupDefaults?.set(data, forKey: Self.configStorageKey)
        }
    }

    #if canImport(FamilyControls)
    private func persistSelection() {
        if let data = try? JSONEncoder().encode(selection) {
            appGroupDefaults?.set(data, forKey: Self.selectionStorageKey)
        }
    }
    #endif
}

public final class KeychainStorage {
    private let service = "com.focuslock.app.keychain"

    public init() {}

    public func save(_ value: String, forKey key: String) -> Bool {
        guard let data = value.data(using: .utf8) else { return false }
        delete(forKey: key)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ]
        return SecItemAdd(query as CFDictionary, nil) == errSecSuccess
    }

    public func read(forKey key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else {
            return nil
        }
        return String(data: data, encoding: .utf8)
    }

    public func delete(forKey key: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key
        ]
        SecItemDelete(query as CFDictionary)
    }
}
