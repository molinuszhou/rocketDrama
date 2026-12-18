import Foundation
import SwiftUI

public struct PlayerSession: Identifiable, Equatable {
    public let id = UUID()
    public let drama: Drama
    public let startEpisodeIndex: Int
    public let resumeSeconds: Int
}

public struct LegalDocumentItem: Identifiable, Equatable {
    public let id = UUID()
    public let title: String
    public let url: URL
}

public struct ServiceAlertState: Identifiable {
    public let id = UUID()
    public let title: String
    public let message: String
    public let retryAction: (() -> Void)?
}

@MainActor
public final class AppViewModel: ObservableObject {
    @Published public var isStartingUp: Bool = true
    @Published public var startupProgress: Double = 0.15
    @Published public var activeTab: MainTab = .home

    @Published public var catalogItems: [Drama] = []
    @Published public var categories: [DramaCategory] = []
    @Published public var selectedCategoryId: Int64? = nil
    @Published public var categoryItems: [Drama] = []
    @Published public var hasMorePages: Bool = false
    @Published public var isLoadingCatalog: Bool = false
    @Published public var isLoadingNextPage: Bool = false

    @Published public var playbackStatus: PlaybackServiceStatus = .unchecked
    @Published public var selectedLanguageTag: String
    @Published public var resolutionPreference: VideoResolutionPreference

    @Published public var activePlayerSession: PlayerSession? = nil
    @Published public var regionPreviewDrama: Drama? = nil
    @Published public var isSearchPresented: Bool = false
    @Published public var searchQuery: String = ""
    @Published public var searchResults: [Drama] = []
    @Published public var isSearching: Bool = false

    @Published public var isSupportedRegionsSheetPresented: Bool = false
    @Published public var isSettingsSheetPresented: Bool = false
    @Published public var isLanguageSheetPresented: Bool = false
    @Published public var legalDocumentSheet: LegalDocumentItem? = nil
    @Published public var serviceAlert: ServiceAlertState? = nil
    @Published public var toastMessage: String? = nil

    @Published public var libraryVersion: Int = 0
    @Published public var simulateRegionRestrictedQA: Bool = false

    public let configuration: AppConfiguration
    public let libraryStore: DramaLibraryStore
    private let provider: DramaverseSDKProvider
    private var currentDiscoveryPage: Int = 1
    private var currentCategoryPage: Int = 1
    private var toastDismissTask: Task<Void, Never>? = nil

    public init(
        configuration: AppConfiguration = AppConfiguration(),
        libraryStore: DramaLibraryStore = DramaLibraryStore(),
        provider: DramaverseSDKProvider? = nil
    ) {
        self.configuration = configuration
        self.libraryStore = libraryStore
        self.provider = provider ?? DramaverseSDKProvider(configuration: configuration)
        self.selectedLanguageTag = libraryStore.selectedLanguageTag
        self.resolutionPreference = libraryStore.resolutionPreference
    }

    public var isRegionUnsupported: Bool {
        playbackStatus.isRegionUnsupported
    }

    public var isLiveSDKActive: Bool {
        provider.isLiveSDKActive
    }

    public var anonymousUID: String {
        libraryStore.anonymousInstallationId
    }

    public func t(_ key: String, _ args: CVarArg...) -> String {
        let template = AppLanguage.text(key, tag: selectedLanguageTag)
        guard !args.isEmpty else { return template }
        return String(format: template, locale: Locale(identifier: selectedLanguageTag), arguments: args)
    }

    public func bootstrap() async {
        isStartingUp = true
        startupProgress = 0.25
        let languages = AppLanguage.dramaverseContentLanguages(for: selectedLanguageTag)
        _ = await provider.initialize(contentLanguages: languages, userId: anonymousUID)
        playbackStatus = provider.playbackStatus
        startupProgress = 0.55
        await loadInitialCatalog()
        startupProgress = 1.0
        try? await Task.sleep(nanoseconds: 250_000_000)
        isStartingUp = false
    }

    public func loadInitialCatalog() async {
        guard !isLoadingCatalog else { return }
        isLoadingCatalog = true
        currentDiscoveryPage = 1
        defer { isLoadingCatalog = false }

        let result = await provider.loadDiscoveryPage(page: 1, pageSize: 20)
        switch result {
        case .success(let payload):
            catalogItems = payload.dramas
            categories = payload.categories
            hasMorePages = payload.hasMore
            if let selectedId = selectedCategoryId,
               let category = categories.first(where: { $0.id == selectedId }) {
                await selectCategory(category)
            }
        case .failure:
            if catalogItems.isEmpty {
                serviceAlert = ServiceAlertState(
                    title: t("service_unavailable_title"),
                    message: t("service_unavailable_message"),
                    retryAction: { [weak self] in
                        Task { await self?.loadInitialCatalog() }
                    }
                )
            }
        }
    }

    public func loadNextCatalogPageIfNeeded() async {
        guard !isLoadingNextPage, hasMorePages else { return }
        isLoadingNextPage = true
        defer { isLoadingNextPage = false }

        if let categoryId = selectedCategoryId {
            let nextPage = currentCategoryPage + 1
            if case .success(let paged) = await provider.loadCategoryPage(categoryId: categoryId, page: nextPage, pageSize: 20) {
                let existingIds = Set(categoryItems.map(\.id))
                let incoming = paged.items.filter { !existingIds.contains($0.id) }
                categoryItems.append(contentsOf: incoming)
                hasMorePages = paged.hasMore && !incoming.isEmpty
                currentCategoryPage = nextPage
            }
        } else {
            let nextPage = currentDiscoveryPage + 1
            if case .success(let payload) = await provider.loadDiscoveryPage(page: nextPage, pageSize: 20) {
                let existingIds = Set(catalogItems.map(\.id))
                let incoming = payload.dramas.filter { !existingIds.contains($0.id) }
                catalogItems.append(contentsOf: incoming)
                hasMorePages = payload.hasMore && !incoming.isEmpty
                currentDiscoveryPage = nextPage
            }
        }
    }

    public func selectCategory(_ category: DramaCategory?) async {
        guard let category else {
            selectedCategoryId = nil
            categoryItems = []
            return
        }
        selectedCategoryId = category.id
        currentCategoryPage = 1
        let result = await provider.loadCategoryPage(categoryId: category.id, page: 1, pageSize: 20)
        if case .success(let paged) = result, selectedCategoryId == category.id {
            categoryItems = paged.items
            hasMorePages = paged.hasMore
        }
    }

    public func displayedTheaterDramas() -> [Drama] {
        if selectedCategoryId != nil {
            return categoryItems
        }
        return catalogItems
    }

    public func performSearch(query: String) async {
        searchQuery = query
        isSearching = true
        defer { isSearching = false }
        let result = await provider.searchPage(keyword: query, page: 1, pageSize: 20)
        if case .success(let paged) = result {
            searchResults = paged.items
        }
    }

    public func openDrama(_ drama: Drama, startEpisodeIndex: Int? = nil, resumeSeconds: Int? = nil) {
        if isRegionUnsupported {
            regionPreviewDrama = drama
            return
        }
        Task {
            let status = await provider.checkPlaybackService()
            playbackStatus = status
            if status.isRegionUnsupported {
                regionPreviewDrama = drama
                return
            }
            guard status.supported else {
                serviceAlert = ServiceAlertState(
                    title: t("service_unavailable_title"),
                    message: t("service_unavailable_message"),
                    retryAction: { [weak self] in
                        self?.openDrama(drama, startEpisodeIndex: startEpisodeIndex, resumeSeconds: resumeSeconds)
                    }
                )
                return
            }
            let saved = libraryStore.checkpoint(for: drama.id)
            let ep = startEpisodeIndex ?? saved?.episodeIndex ?? 0
            let sec = resumeSeconds ?? (startEpisodeIndex == nil ? (saved?.positionSeconds ?? 0) : 0)
            activePlayerSession = PlayerSession(
                drama: drama,
                startEpisodeIndex: max(0, min(ep, drama.totalEpisodes - 1)),
                resumeSeconds: max(0, sec)
            )
        }
    }

    public func handleSceneDidBecomeActive() async {
        guard playbackStatus.checked && !playbackStatus.supported else { return }
        let refreshed = await provider.checkPlaybackService()
        playbackStatus = refreshed
    }

    public func setSimulateRegionRestrictedQA(_ enabled: Bool) {
        simulateRegionRestrictedQA = enabled
        provider.simulateRegionRestrictedInPreview = enabled
        Task {
            playbackStatus = await provider.checkPlaybackService()
        }
    }

    public func isFavorite(_ dramaId: String) -> Bool {
        _ = libraryVersion
        return libraryStore.isFavorite(dramaId)
    }

    @discardableResult
    public func toggleFavorite(_ drama: Drama) -> Bool {
        let saved = libraryStore.toggleFavorite(drama)
        libraryVersion += 1
        showToast(saved ? t("favorite_added") : t("favorite_removed"))
        return saved
    }

    public func saveWatchProgress(drama: Drama, episodeIndex: Int, positionSeconds: Int) {
        libraryStore.saveWatchProgress(drama: drama, episodeIndex: episodeIndex, positionSeconds: positionSeconds)
        libraryVersion += 1
    }

    public func checkpoint(for dramaId: String) -> WatchCheckpoint? {
        _ = libraryVersion
        return libraryStore.checkpoint(for: dramaId)
    }

    public func recentWatchedDramas() -> [Drama] {
        _ = libraryVersion
        return libraryStore.recentWatchedDramas(from: catalogItems)
    }

    public func favoriteDramas() -> [Drama] {
        _ = libraryVersion
        return libraryStore.favoriteDramas(from: catalogItems)
    }

    public func selectLanguage(_ tag: String) {
        selectedLanguageTag = tag
        libraryStore.selectedLanguageTag = tag
        provider.setContentLanguages(AppLanguage.dramaverseContentLanguages(for: tag))
        isLanguageSheetPresented = false
        Task {
            await loadInitialCatalog()
        }
    }

    public func setResolutionPreference(_ preference: VideoResolutionPreference) {
        resolutionPreference = preference
        libraryStore.resolutionPreference = preference
    }

    public func openPrivacyPolicy() {
        legalDocumentSheet = LegalDocumentItem(
            title: t("privacy_terms"),
            url: configuration.privacyPolicyURL
        )
    }

    public func openTermsOfUse() {
        legalDocumentSheet = LegalDocumentItem(
            title: t("terms_of_use"),
            url: configuration.termsOfUseURL
        )
    }

    public func showToast(_ message: String) {
        toastDismissTask?.cancel()
        withAnimation(.easeOut(duration: 0.2)) {
            toastMessage = message
        }
        toastDismissTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            guard !Task.isCancelled else { return }
            withAnimation(.easeIn(duration: 0.2)) {
                self?.toastMessage = nil
            }
        }
    }
}
