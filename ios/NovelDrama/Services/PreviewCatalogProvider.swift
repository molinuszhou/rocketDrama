import Foundation
import UIKit

/// Self-contained curated preview catalog used when the proprietary Dramaverse iOS binary SDK
/// is not yet linked or credentials are not yet configured in LocalSecrets.xcconfig.
public final class PreviewCatalogProvider: ShortDramaProviding {
    public var isLiveSDKActive: Bool { false }
    public private(set) var playbackStatus: PlaybackServiceStatus = .unchecked
    public var simulateRegionRestricted: Bool = false

    private let catalog: [Drama] = [
        Drama(
            id: "preview-billionaire-vow",
            title: "The CEO's Secret Vow",
            synopsis: "Betrayed on her wedding eve, Clara signs a one-year contract marriage with tech mogul Ethan Vance—only to discover he has loved her in secret for seven years.",
            totalEpisodes: 68,
            genres: ["CEO Romance", "Sweet Love"],
            language: "en",
            accentHex: 0xD7F75B
        ),
        Drama(
            id: "preview-ashes-empire",
            title: "Ashes of the Heiress",
            synopsis: "Cast out by the family she built, Victoria returns three years later as the mysterious majority shareholder ready to reclaim every stolen share.",
            totalEpisodes: 74,
            genres: ["Revenge", "Comeback"],
            language: "en",
            accentHex: 0xFF4757
        ),
        Drama(
            id: "preview-jade-empress",
            title: "Crown of Jade & Moonlight",
            synopsis: "A modern forensic physician awakens inside an imperial harem intrigue and teams up with a cold-hearted prince to uncover a decades-old conspiracy.",
            totalEpisodes: 82,
            genres: ["Historical", "Mystery"],
            language: "en",
            accentHex: 0xF5D77F
        ),
        Drama(
            id: "preview-midnight-contract",
            title: "Midnight Double-Cross",
            synopsis: "When an undercover negotiator realizes her prime witness is her estranged husband, every midnight exchange becomes a race against betrayal.",
            totalEpisodes: 56,
            genres: ["Urban Thriller", "Drama"],
            language: "en",
            accentHex: 0x34D399
        ),
        Drama(
            id: "preview-flash-marriage",
            title: "Marry Me Before Dawn",
            synopsis: "To rescue her late mother's studio, Nora marries a stranger outside City Hall—never expecting her quiet husband to own the city's tallest tower.",
            totalEpisodes: 64,
            genres: ["Quick Marriage", "CEO Romance"],
            language: "en",
            accentHex: 0xB5EC46
        ),
        Drama(
            id: "preview-second-chance-1998",
            title: "Rewind to Our Golden Summer",
            synopsis: "Given one chance to relive the autumn of 1998, Leo rewrites his family's fortune and refuses to let his childhood sweetheart slip away.",
            totalEpisodes: 60,
            genres: ["Time Travel", "Romance"],
            language: "en",
            accentHex: 0xF5D77F
        ),
        Drama(
            id: "preview-hidden-tycoon",
            title: "Underestimated Heir",
            synopsis: "Mocked as a delivery rider by his in-laws, Lucas finally lifts the five-year seal on his grandfather's global syndicate.",
            totalEpisodes: 90,
            genres: ["Comeback", "Tycoon"],
            language: "en",
            accentHex: 0xD7F75B
        ),
        Drama(
            id: "preview-silent-alibi",
            title: "Alibi in Crimson Silk",
            synopsis: "A master restorer decodes hidden messages woven into antique tapestries, exposing the true mastermind behind an art-world heist.",
            totalEpisodes: 52,
            genres: ["Mystery", "Revenge"],
            language: "en",
            accentHex: 0xFF4757
        )
    ]

    private let categoryList: [DramaCategory] = [
        DramaCategory(id: 1706, name: "CEO Romance", contentCount: 24),
        DramaCategory(id: 1704, name: "Revenge", contentCount: 19),
        DramaCategory(id: 1901, name: "Sweet Love", contentCount: 22),
        DramaCategory(id: 6, name: "Historical", contentCount: 14),
        DramaCategory(id: 4, name: "Mystery", contentCount: 16),
        DramaCategory(id: 1701, name: "Comeback", contentCount: 21)
    ]

    public init() {}

    public func initialize(contentLanguages: [String], userId: String) async -> Result<Void, Error> {
        _ = await checkPlaybackService()
        return .success(())
    }

    public func setContentLanguages(_ languages: [String]) {}

    public func checkPlaybackService() async -> PlaybackServiceStatus {
        let status = simulateRegionRestricted
            ? PlaybackServiceStatus(
                checked: true,
                supported: false,
                availability: .regionNotSupported,
                reason: "NOT_SUPPORT"
            )
            : PlaybackServiceStatus(
                checked: true,
                supported: true,
                availability: .supported,
                reason: "SUPPORT"
            )
        playbackStatus = status
        return status
    }

    public func loadDiscoveryPage(page: Int, pageSize: Int) async -> Result<(dramas: [Drama], categories: [DramaCategory], hasMore: Bool), Error> {
        if page <= 1 {
            return .success((dramas: catalog, categories: categoryList, hasMore: false))
        }
        return .success((dramas: [], categories: categoryList, hasMore: false))
    }

    public func loadCategoryPage(categoryId: Int64, page: Int, pageSize: Int) async -> Result<PagedDramas, Error> {
        guard page <= 1, let category = categoryList.first(where: { $0.id == categoryId }) else {
            return .success(PagedDramas(items: [], hasMore: false))
        }
        let filtered = catalog.filter { drama in
            drama.genres.contains(where: { $0.localizedCaseInsensitiveContains(category.name) })
        }
        return .success(PagedDramas(items: filtered.isEmpty ? catalog : filtered, hasMore: false))
    }

    public func searchPage(keyword: String, page: Int, pageSize: Int) async -> Result<PagedDramas, Error> {
        guard page <= 1 else {
            return .success(PagedDramas(items: [], hasMore: false))
        }
        let query = keyword.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else {
            return .success(PagedDramas(items: catalog, hasMore: false))
        }
        let matches = catalog.filter { drama in
            drama.title.localizedCaseInsensitiveContains(query) ||
            drama.synopsis.localizedCaseInsensitiveContains(query) ||
            drama.genres.contains(where: { $0.localizedCaseInsensitiveContains(query) })
        }
        return .success(PagedDramas(items: matches, hasMore: false))
    }

    public func makeNativePlayerViewController(
        for drama: Drama,
        startEpisodeIndex: Int,
        startPositionSeconds: Int,
        callbacks: NativePlayerCallbacks
    ) -> UIViewController? {
        nil
    }
}
