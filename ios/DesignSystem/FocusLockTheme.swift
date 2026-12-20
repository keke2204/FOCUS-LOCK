import SwiftUI

public enum FocusLockColors {
    public static let mainBackground = Color(hex: 0x101211)
    public static let trueBlackBackground = Color(hex: 0x070807)
    public static let secondarySurface = Color(hex: 0x181D19)
    public static let elevatedSurface = Color(hex: 0x252C26)
    public static let primaryAccent = Color(hex: 0xB9F36B)
    public static let onPrimaryAccent = Color(hex: 0x0E130A)
    public static let primaryText = Color(hex: 0xF3F5EF)
    public static let secondaryText = Color(hex: 0xA5ADA4)
    public static let warning = Color(hex: 0xE6A84A)
    public static let error = Color(hex: 0xE36D70)
    public static let divider = Color(hex: 0x242B25)
}

public enum FocusLockSpacing {
    public static let base: CGFloat = 4
    public static let compact: CGFloat = 8
    public static let standard: CGFloat = 16
    public static let section: CGFloat = 24
    public static let largeSection: CGFloat = 32
    public static let horizontalPadding: CGFloat = 20
    public static let buttonHeight: CGFloat = 52
    public static let radiusSmall: CGFloat = 8
    public static let radiusStandard: CGFloat = 14
    public static let radiusLarge: CGFloat = 20
}

public extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}

public struct FocusLockCard<Content: View>: View {
    private let elevated: Bool
    private let content: Content

    public init(elevated: Bool = false, @ViewBuilder content: () -> Content) {
        self.elevated = elevated
        self.content = content()
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            content
        }
        .padding(FocusLockSpacing.standard)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(elevated ? FocusLockColors.elevatedSurface : FocusLockColors.secondarySurface)
        .overlay(
            RoundedRectangle(cornerRadius: FocusLockSpacing.radiusStandard)
                .stroke(FocusLockColors.divider, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: FocusLockSpacing.radiusStandard))
    }
}

public struct FocusLockPrimaryButton: View {
    private let title: String
    private let action: () -> Void

    public init(_ title: String, action: @escaping () -> Void) {
        self.title = title
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(FocusLockColors.onPrimaryAccent)
                .frame(maxWidth: .infinity, minHeight: FocusLockSpacing.buttonHeight)
                .background(FocusLockColors.primaryAccent)
                .clipShape(RoundedRectangle(cornerRadius: FocusLockSpacing.radiusStandard))
        }
    }
}
