import Foundation

#if canImport(ManagedSettings) && canImport(ManagedSettingsUI) && canImport(UIKit)
import ManagedSettings
import ManagedSettingsUI
import UIKit

public final class FocusLockShieldConfigurationProvider: ShieldConfigurationDataSource {

    public override func configuration(shielding application: Application) -> ShieldConfiguration {
        buildConfiguration(title: application.localizedDisplayName ?? "Restricted App")
    }

    public override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        buildConfiguration(title: application.localizedDisplayName ?? "Restricted App")
    }

    public override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        buildConfiguration(title: webDomain.domain ?? "Restricted Domain")
    }

    private func buildConfiguration(title: String) -> ShieldConfiguration {
        let background = UIColor(red: 7 / 255.0, green: 8 / 255.0, blue: 7 / 255.0, alpha: 1.0)
        let primaryText = UIColor(red: 243 / 255.0, green: 245 / 255.0, blue: 239 / 255.0, alpha: 1.0)
        let secondaryText = UIColor(red: 165 / 255.0, green: 173 / 255.0, blue: 164 / 255.0, alpha: 1.0)
        let accent = UIColor(red: 185 / 255.0, green: 243 / 255.0, blue: 107 / 255.0, alpha: 1.0)
        let onAccent = UIColor(red: 14 / 255.0, green: 19 / 255.0, blue: 10 / 255.0, alpha: 1.0)

        return ShieldConfiguration(
            backgroundBlurStyle: .systemUltraThinMaterialDark,
            backgroundColor: background,
            icon: UIImage(systemName: "lock.fill"),
            title: ShieldConfiguration.Label(text: "OWN YOUR ATTENTION.", color: primaryText),
            subtitle: ShieldConfiguration.Label(
                text: "\(title) is locked by FOCUS LOCK until your next scheduled reset or focus session end.",
                color: secondaryText
            ),
            primaryButtonLabel: ShieldConfiguration.Label(text: "Close", color: onAccent),
            primaryButtonBackgroundColor: accent
        )
    }
}
#endif
