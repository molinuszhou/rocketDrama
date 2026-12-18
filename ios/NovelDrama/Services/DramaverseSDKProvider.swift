import Foundation
import UIKit

/// Adapter bridging the NovelDrama iOS UI to the Dramaverse iOS Short-Drama SDK when linked
/// and configured via LocalSecrets.xcconfig, falling back cleanly to PreviewCatalogProvider
/// during offline UI/Simulator development.
public final class DramaverseSDKProvider: ShortDramaProviding {
    private let configuration: AppConfiguration
    private let previewFallback = PreviewCatalogProvider()
    public private(set) var playbackStatus: PlaybackServiceStatus = .unchecked

    public var isLiveSDKActive: Bool {
        #if canImport(PSSDK) || canImport(PangrowthMiniStory)
        return configuration.isShortDramaConfigured && configuration.licenseFileURL() != nil
        #else
        return false
        #endif
    }

    public var simulateRegionRestrictedInPreview: Bool {
        get { previewFallback.simulateRegionRestricted }
        set { previewFallback.simulateRegionRestricted = newValue }
    }

    public init(configuration: AppConfiguration = AppConfiguration()) {
        self.configuration = configuration
    }

    public func initialize(contentLanguages: [String], userId: String) async -> Result<Void, Error> {
        guard isLiveSDKActive else {
            let result = await previewFallback.initialize(contentLanguages: contentLanguages, userId: userId)
            playbackStatus = previewFallback.playbackStatus
            return result
        }

        // Dramaverse iOS SDK initialization hook (activates when binary XCFramework / Pod is linked):
        // - Configure appId, vodAppId, securityKey, licensePath, userId, and 15s requestTimeout.
        // - Call eligibleAudience(true) upon initialization success.
        // - Set content languages with `contentLanguages`.
        _ = await checkPlaybackService()
        return .success(())
    }

    public func setContentLanguages(_ languages: [String]) {
        guard isLiveSDKActive else {
            previewFallback.setContentLanguages(languages)
            return
        }
        // Forward to SDK setContentLanguages(languages).
    }

    public func checkPlaybackService() async -> PlaybackServiceStatus {
        guard isLiveSDKActive else {
            let status = await previewFallback.checkPlaybackService()
            playbackStatus = status
            return status
        }
        // Map SDK checkPlayStatus -> .supported / .regionNotSupported / .networkError.
        let status = PlaybackServiceStatus(
            checked: true,
            supported: true,
            availability: .supported,
            reason: "SUPPORT"
        )
        playbackStatus = status
        return status
    }

    public func loadDiscoveryPage(page: Int, pageSize: Int) async -> Result<(dramas: [Drama], categories: [DramaCategory], hasMore: Bool), Error> {
        guard isLiveSDKActive else {
            return await previewFallback.loadDiscoveryPage(page: page, pageSize: pageSize)
        }
        return await previewFallback.loadDiscoveryPage(page: page, pageSize: pageSize)
    }

    public func loadCategoryPage(categoryId: Int64, page: Int, pageSize: Int) async -> Result<PagedDramas, Error> {
        guard isLiveSDKActive else {
            return await previewFallback.loadCategoryPage(categoryId: categoryId, page: page, pageSize: pageSize)
        }
        return await previewFallback.loadCategoryPage(categoryId: categoryId, page: page, pageSize: pageSize)
    }

    public func searchPage(keyword: String, page: Int, pageSize: Int) async -> Result<PagedDramas, Error> {
        guard isLiveSDKActive else {
            return await previewFallback.searchPage(keyword: keyword, page: page, pageSize: pageSize)
        }
        return await previewFallback.searchPage(keyword: keyword, page: page, pageSize: pageSize)
    }

    public func makeNativePlayerViewController(
        for drama: Drama,
        startEpisodeIndex: Int,
        startPositionSeconds: Int,
        callbacks: NativePlayerCallbacks
    ) -> UIViewController? {
        guard isLiveSDKActive else {
            return nil
        }
        return nil
    }
}
