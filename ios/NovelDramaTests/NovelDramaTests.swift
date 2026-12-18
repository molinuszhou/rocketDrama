import XCTest
@testable import NovelDrama

final class NovelDramaTests: XCTestCase {
    func testDramaverseContentLanguageMappingAndFrenchFallback() {
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "en"), ["en"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "pt-BR"), ["pt"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "es"), ["es"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "id"), ["in"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "zh-CN"), ["zh_hans"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "zh-TW"), ["zh_hant"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "ar"), ["ar"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "fr"), ["en"])
        XCTAssertEqual(AppLanguage.dramaverseContentLanguages(for: "de-DE"), ["en"])
    }

    func testRegionUnsupportedErrorDetection() {
        XCTAssertTrue(RegionLicensingCatalog.isRegionUnsupportedError(code: 10011, message: "Currently Not Available In Your Region"))
        XCTAssertTrue(RegionLicensingCatalog.isRegionUnsupportedError(code: -1, message: "NOT_SUPPORT"))
        XCTAssertTrue(RegionLicensingCatalog.isRegionUnsupportedError(code: -1, message: "Currently not available in your region"))
        XCTAssertFalse(RegionLicensingCatalog.isRegionUnsupportedError(code: -1, message: "Unable to resolve host"))
    }

    func testSupportedRegionsCountIs41() {
        XCTAssertEqual(RegionLicensingCatalog.supportedRegionCodes.count, 41)
        XCTAssertEqual(Set(RegionLicensingCatalog.supportedRegionCodes).count, 41)
        XCTAssertFalse(RegionLicensingCatalog.supportedRegionCodes.contains("US"))
        XCTAssertFalse(RegionLicensingCatalog.supportedRegionCodes.contains("IN"))
    }

    func testDramaLibraryStoreFavoritesAndWatchHistoryPersistence() {
        let suiteName = "NovelDramaTests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let store = DramaLibraryStore(userDefaults: defaults)
        let first = Drama(id: "d-1", title: "Alpha Drama", synopsis: "Synopsis A", totalEpisodes: 20)
        let second = Drama(id: "d-2", title: "Beta Drama", synopsis: "Synopsis B", totalEpisodes: 30)

        XCTAssertFalse(store.isFavorite(first.id))
        XCTAssertTrue(store.toggleFavorite(first))
        XCTAssertTrue(store.isFavorite(first.id))
        XCTAssertEqual(store.favoriteDramas().map(\.id), ["d-1"])

        store.saveWatchProgress(drama: first, episodeIndex: 2, positionSeconds: 45, timestampMillis: 1000)
        store.saveWatchProgress(drama: second, episodeIndex: 5, positionSeconds: 12, timestampMillis: 2000)

        XCTAssertEqual(store.recentWatchedDramas().map(\.id), ["d-2", "d-1"])
        XCTAssertEqual(store.checkpoint(for: "d-2")?.episodeIndex, 5)
        XCTAssertEqual(store.checkpoint(for: "d-2")?.positionSeconds, 12)

        XCTAssertFalse(store.toggleFavorite(first))
        XCTAssertTrue(store.favoriteDramas().isEmpty)

        store.clearAllLocalData()
        XCTAssertTrue(store.recentWatchedDramas().isEmpty)
    }

    func testWhiteLabelLegalUrlsUseWwwJoyelleasia() {
        XCTAssertEqual(
            AppConfiguration.defaultPrivacyPolicyURLString,
            "https://www.joyelleasia.com/noveldrama/privacy-policy.html"
        )
        XCTAssertEqual(
            AppConfiguration.defaultTermsOfUseURLString,
            "https://www.joyelleasia.com/noveldrama/terms-of-use.html"
        )
        XCTAssertEqual(AppConfiguration.defaultSupportEmail, "contact@joyelleasia.com")
    }
}
