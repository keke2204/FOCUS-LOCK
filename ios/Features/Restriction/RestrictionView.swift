import SwiftUI

public enum iOSLockScreenReason: String {
    case dailyAllowanceExhausted = "DAILY_ALLOWANCE_EXHAUSTED"
    case focusSessionActive = "FOCUS_SESSION_ACTIVE"
    case permissionRevoked = "PERMISSION_REVOKED"
    case entitlementUnavailable = "ENTITLEMENT_UNAVAILABLE"
}

public struct RestrictionView: View {
    public let appName: String
    public let reason: iOSLockScreenReason
    public let nextResetText: String
    public let onDismiss: () -> Void

    public init(appName: String, reason: iOSLockScreenReason, nextResetText: String, onDismiss: @escaping () -> Void) {
        self.appName = appName
        self.reason = reason
        self.nextResetText = nextResetText
        self.onDismiss = onDismiss
    }

    public var body: some View {
        VStack(spacing: FocusLockSpacing.section) {
            Spacer()
            Text(appName.uppercased())
                .font(.system(size: 18, weight: .semibold))
                .foregroundColor(FocusLockColors.secondaryText)
            Text(reason == .focusSessionActive ? "STAY IN FOCUS." : "TIME IS UP.")
                .font(.system(size: 32, weight: .bold))
                .foregroundColor(FocusLockColors.primaryText)
            Text(explanation)
                .font(.system(size: 16))
                .foregroundColor(FocusLockColors.secondaryText)
                .multilineTextAlignment(.center)
            Spacer()
            FocusLockPrimaryButton("Return to FOCUS LOCK", action: onDismiss)
        }
        .padding(FocusLockSpacing.horizontalPadding)
        .background(FocusLockColors.trueBlackBackground.ignoresSafeArea())
    }

    private var explanation: String {
        switch reason {
        case .dailyAllowanceExhausted:
            return "Your daily allowance has been used. Next allowance available at \(nextResetText)."
        case .focusSessionActive:
            return "Restricted during your active Focus Session."
        case .permissionRevoked:
            return "FamilyControls authorization is missing or revoked."
        case .entitlementUnavailable:
            return "Apple's Family Controls distribution entitlement is required for system shield enforcement."
        }
    }
}
