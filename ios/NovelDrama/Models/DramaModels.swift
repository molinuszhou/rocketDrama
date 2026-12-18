import Foundation

public struct DramaEpisode: Identifiable, Codable, Hashable {
    public let id: String
    public let dramaId: String
    public let index: Int
    public let title: String
    public let durationSeconds: Int
    public let streamURL: URL?

    public init(
        id: String,
        dramaId: String,
        index: Int,
        title: String,
        durationSeconds: Int,
        streamURL: URL? = nil
    ) {
        self.id = id
        self.dramaId = dramaId
        self.index = index
        self.title = title
        self.durationSeconds = durationSeconds
        self.streamURL = streamURL
    }
}

public struct Drama: Identifiable, Codable, Hashable {
    public let id: String
    public let title: String
    public let synopsis: String
    public let coverURL: URL?
    public let totalEpisodes: Int
    public let genres: [String]
    public let language: String
    public let accentHex: UInt32
    public let sampleVideoURL: URL?
    public let episodes: [DramaEpisode]

    public init(
        id: String,
        title: String,
        synopsis: String,
        coverURL: URL? = nil,
        totalEpisodes: Int,
        genres: [String] = [],
        language: String = "en",
        accentHex: UInt32 = 0xD7F75B,
        sampleVideoURL: URL? = nil,
        episodes: [DramaEpisode]? = nil
    ) {
        let count = max(1, totalEpisodes)
        self.id = id
        self.title = title
        self.synopsis = synopsis
        self.coverURL = coverURL
        self.totalEpisodes = count
        self.genres = genres
        self.language = language
        self.accentHex = accentHex
        self.sampleVideoURL = sampleVideoURL
        self.episodes = episodes ?? (0..<count).map { idx in
            DramaEpisode(
                id: "\(id)-ep-\(idx + 1)",
                dramaId: id,
                index: idx,
                title: "Episode \(idx + 1)",
                durationSeconds: 75 + (idx % 4) * 15,
                streamURL: sampleVideoURL
            )
        }
    }
}

public struct DramaCategory: Identifiable, Hashable {
    public let id: Int64
    public let name: String
    public let contentCount: Int

    public init(id: Int64, name: String, contentCount: Int = 0) {
        self.id = id
        self.name = name
        self.contentCount = contentCount
    }
}

public struct PagedDramas {
    public let items: [Drama]
    public let hasMore: Bool

    public init(items: [Drama], hasMore: Bool) {
        self.items = items
        self.hasMore = hasMore
    }
}

public enum PlaybackAvailability: String, Equatable {
    case unchecked = "UNCHECKED"
    case supported = "SUPPORT"
    case regionNotSupported = "NOT_SUPPORT"
    case networkError = "NETWORK_ERROR"
}

public struct PlaybackServiceStatus: Equatable {
    public let checked: Bool
    public let supported: Bool
    public let availability: PlaybackAvailability
    public let reason: String

    public init(
        checked: Bool,
        supported: Bool,
        availability: PlaybackAvailability,
        reason: String
    ) {
        self.checked = checked
        self.supported = supported
        self.availability = availability
        self.reason = reason
    }

    public var isRegionUnsupported: Bool {
        availability == .regionNotSupported
    }

    public static let unchecked = PlaybackServiceStatus(
        checked: false,
        supported: false,
        availability: .unchecked,
        reason: "Playback service has not been checked"
    )
}

public struct PlaybackFailure: Equatable {
    public let code: Int
    public let message: String
    public let isRegionUnsupported: Bool

    public init(code: Int, message: String, isRegionUnsupported: Bool) {
        self.code = code
        self.message = message
        self.isRegionUnsupported = isRegionUnsupported
    }
}

public struct WatchCheckpoint: Codable, Hashable {
    public let dramaId: String
    public let episodeIndex: Int
    public let positionSeconds: Int
    public let lastWatchedAtMillis: Int64

    public init(
        dramaId: String,
        episodeIndex: Int,
        positionSeconds: Int,
        lastWatchedAtMillis: Int64
    ) {
        self.dramaId = dramaId
        self.episodeIndex = max(0, episodeIndex)
        self.positionSeconds = max(0, positionSeconds)
        self.lastWatchedAtMillis = lastWatchedAtMillis
    }
}

public enum VideoResolutionPreference: String, Codable, CaseIterable {
    case hd
    case dataSaver
}

public enum MainTab: String, CaseIterable {
    case home
    case theater
    case rewards
    case profile

    public var titleKey: String {
        switch self {
        case .home: return "discover"
        case .theater: return "home"
        case .rewards: return "rewards"
        case .profile: return "profile"
        }
    }

    public var systemImage: String {
        switch self {
        case .home: return "play.rectangle.fill"
        case .theater: return "film.stack.fill"
        case .rewards: return "gift.fill"
        case .profile: return "person.fill"
        }
    }
}

public enum RegionLicensingCatalog {
    public static let errorCodeRegionNotAvailable = 10011

    /// ISO 3166-1 alpha-2 codes for the 41 regions authorized under Dramaverse content licensing.
    public static let supportedRegionCodes: [String] = [
        // Asia-Pacific (12)
        "TW", "TH", "VN", "MY", "ID", "PH", "SG", "KH", "JP", "KR", "AU", "NZ",
        // Latin America (8)
        "BR", "AR", "CL", "CO", "EC", "PE", "UY", "MX",
        // Middle East & South/Central Asia (13)
        "SA", "AE", "TR", "KZ", "PK", "KW", "IQ", "QA", "JO", "OM", "BH", "LB", "LK",
        // Eastern Europe & Caucasus (3)
        "AZ", "BY", "UA",
        // Africa (5)
        "EG", "ZA", "MA", "KE", "DZ"
    ]

    public static func isRegionUnsupportedError(code: Int, message: String?) -> Bool {
        if code == errorCodeRegionNotAvailable {
            return true
        }
        let lowered = (message ?? "").lowercased()
        return lowered.contains("not available in your region") ||
            lowered.contains("not_support") ||
            lowered.contains("country_not_support")
    }
}
