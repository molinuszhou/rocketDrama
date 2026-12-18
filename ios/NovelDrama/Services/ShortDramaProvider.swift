import Foundation
import UIKit

public struct NativePlayerCallbacks {
    public let onEpisodeStarted: (Int) -> Void
    public let onProgressChanged: (Int, Int, Int) -> Void
    public let onEpisodeCompleted: (Int) -> Void
    public let onPlaybackFailure: (PlaybackFailure) -> Void
    public let onCloseRequested: () -> Void

    public init(
        onEpisodeStarted: @escaping (Int) -> Void,
        onProgressChanged: @escaping (Int, Int, Int) -> Void,
        onEpisodeCompleted: @escaping (Int) -> Void,
        onPlaybackFailure: @escaping (PlaybackFailure) -> Void,
        onCloseRequested: @escaping () -> Void
    ) {
        self.onEpisodeStarted = onEpisodeStarted
        self.onProgressChanged = onProgressChanged
        self.onEpisodeCompleted = onEpisodeCompleted
        self.onPlaybackFailure = onPlaybackFailure
        self.onCloseRequested = onCloseRequested
    }
}

public protocol ShortDramaProviding: AnyObject {
    var isLiveSDKActive: Bool { get }
    var playbackStatus: PlaybackServiceStatus { get }

    func initialize(contentLanguages: [String], userId: String) async -> Result<Void, Error>
    func setContentLanguages(_ languages: [String])
    func checkPlaybackService() async -> PlaybackServiceStatus
    func loadDiscoveryPage(page: Int, pageSize: Int) async -> Result<(dramas: [Drama], categories: [DramaCategory], hasMore: Bool), Error>
    func loadCategoryPage(categoryId: Int64, page: Int, pageSize: Int) async -> Result<PagedDramas, Error>
    func searchPage(keyword: String, page: Int, pageSize: Int) async -> Result<PagedDramas, Error>
    func makeNativePlayerViewController(
        for drama: Drama,
        startEpisodeIndex: Int,
        startPositionSeconds: Int,
        callbacks: NativePlayerCallbacks
    ) -> UIViewController?
}
