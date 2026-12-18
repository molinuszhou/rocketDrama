import Foundation

/// Central runtime configuration resolved from Info.plist / Base.xcconfig (and optional LocalSecrets.xcconfig).
public struct AppConfiguration {
    public static let defaultPrivacyPolicyURLString = "https://www.joyelleasia.com/noveldrama/privacy-policy.html"
    public static let defaultTermsOfUseURLString = "https://www.joyelleasia.com/noveldrama/terms-of-use.html"
    public static let defaultSupportEmail = "contact@joyelleasia.com"
    public static let developerEntity = "Joyelle Asia Limited"
    public static let storeDisplayName = "NovelDrama - Short Dramas"

    public let bundleIdentifier: String
    public let appVersion: String
    public let buildNumber: String
    public let privacyPolicyURL: URL
    public let termsOfUseURL: URL
    public let supportEmail: String
    public let shortDramaAppID: String
    public let shortDramaVodAppID: String
    public let shortDramaLicenseAsset: String
    public let shortDramaSecurityKey: String

    public init(bundle: Bundle = .main) {
        let info = bundle.infoDictionary ?? [:]
        self.bundleIdentifier = bundle.bundleIdentifier ?? "com.rocketfire.novdrama"
        self.appVersion = (info["CFBundleShortVersionString"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .nonEmpty ?? "1.0.0"
        self.buildNumber = (info["CFBundleVersion"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .nonEmpty ?? "1"

        let privacyRaw = (info["NovelDramaPrivacyURL"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .nonEmpty ?? Self.defaultPrivacyPolicyURLString
        let termsRaw = (info["NovelDramaTermsURL"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .nonEmpty ?? Self.defaultTermsOfUseURLString

        self.privacyPolicyURL = URL(string: privacyRaw) ?? URL(string: Self.defaultPrivacyPolicyURLString)!
        self.termsOfUseURL = URL(string: termsRaw) ?? URL(string: Self.defaultTermsOfUseURLString)!
        self.supportEmail = (info["NovelDramaSupportEmail"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .nonEmpty ?? Self.defaultSupportEmail

        self.shortDramaAppID = ((info["ShortDramaAppID"] as? String) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        self.shortDramaVodAppID = ((info["ShortDramaVodAppID"] as? String) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        self.shortDramaLicenseAsset = ((info["ShortDramaLicenseAsset"] as? String) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        self.shortDramaSecurityKey = ((info["ShortDramaSecurityKey"] as? String) ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    public var isShortDramaConfigured: Bool {
        !shortDramaAppID.isEmpty &&
        !shortDramaVodAppID.isEmpty &&
        !shortDramaLicenseAsset.isEmpty &&
        !shortDramaSecurityKey.isEmpty
    }

    public func licenseFileURL(in bundle: Bundle = .main) -> URL? {
        let trimmed = shortDramaLicenseAsset.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard !trimmed.isEmpty else { return nil }
        if let direct = bundle.resourceURL?.appendingPathComponent(trimmed),
           FileManager.default.fileExists(atPath: direct.path) {
            return direct
        }
        let filename = (trimmed as NSString).lastPathComponent
        let base = (filename as NSString).deletingPathExtension
        let ext = (filename as NSString).pathExtension
        if !base.isEmpty, let url = bundle.url(forResource: base, withExtension: ext.isEmpty ? nil : ext) {
            return url
        }
        return nil
    }
}

private extension String {
    var nonEmpty: String? {
        isEmpty ? nil : self
    }
}
