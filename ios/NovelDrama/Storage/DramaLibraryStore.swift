import Foundation

/// On-device persistence for anonymous UID, language, favorites, snapshots, and watch checkpoints.
/// Never transmits user library data off-device.
public final class DramaLibraryStore {
    private let defaults: UserDefaults

    private enum Keys {
        static let installationId = "noveldrama.anonymous_installation_id"
        static let languageTag = "noveldrama.language_tag"
        static let resolutionPreference = "noveldrama.resolution_preference"
        static let favoriteIDs = "noveldrama.favorite_drama_ids"
        static let dramaSnapshots = "noveldrama.drama_snapshots"
        static let watchCheckpoints = "noveldrama.watch_checkpoints"
    }

    public init(userDefaults: UserDefaults = .standard) {
        self.defaults = userDefaults
    }

    public var anonymousInstallationId: String {
        if let existing = defaults.string(forKey: Keys.installationId), !existing.isEmpty {
            return existing
        }
        let generated = UUID().uuidString
        defaults.set(generated, forKey: Keys.installationId)
        return generated
    }

    public var selectedLanguageTag: String {
        get { defaults.string(forKey: Keys.languageTag) ?? AppLanguage.defaultTag() }
        set { defaults.set(newValue, forKey: Keys.languageTag) }
    }

    public var resolutionPreference: VideoResolutionPreference {
        get {
            guard let raw = defaults.string(forKey: Keys.resolutionPreference),
                  let pref = VideoResolutionPreference(rawValue: raw) else {
                return .hd
            }
            return pref
        }
        set { defaults.set(newValue.rawValue, forKey: Keys.resolutionPreference) }
    }

    public func isFavorite(_ dramaId: String) -> Bool {
        favoriteIDSet().contains(dramaId)
    }

    @discardableResult
    public func toggleFavorite(_ drama: Drama) -> Bool {
        var ids = favoriteIDSet()
        let nowFavorite: Bool
        if ids.contains(drama.id) {
            ids.remove(drama.id)
            nowFavorite = false
        } else {
            ids.insert(drama.id)
            saveSnapshot(drama)
            nowFavorite = true
        }
        defaults.set(Array(ids).sorted(), forKey: Keys.favoriteIDs)
        return nowFavorite
    }

    public func saveSnapshot(_ drama: Drama) {
        var map = loadSnapshots()
        map[drama.id] = drama
        if let data = try? JSONEncoder().encode(map) {
            defaults.set(data, forKey: Keys.dramaSnapshots)
        }
    }

    public func saveWatchProgress(
        drama: Drama,
        episodeIndex: Int,
        positionSeconds: Int,
        timestampMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    ) {
        saveSnapshot(drama)
        var checkpoints = loadCheckpoints()
        checkpoints[drama.id] = WatchCheckpoint(
            dramaId: drama.id,
            episodeIndex: episodeIndex,
            positionSeconds: positionSeconds,
            lastWatchedAtMillis: timestampMillis
        )
        if let data = try? JSONEncoder().encode(checkpoints) {
            defaults.set(data, forKey: Keys.watchCheckpoints)
        }
    }

    public func checkpoint(for dramaId: String) -> WatchCheckpoint? {
        loadCheckpoints()[dramaId]
    }

    public func recentWatchedDramas(from liveCatalog: [Drama] = []) -> [Drama] {
        let liveById = Dictionary(uniqueKeysWithValues: liveCatalog.map { ($0.id, $0) })
        let snapshots = loadSnapshots()
        return loadCheckpoints().values
            .sorted { $0.lastWatchedAtMillis > $1.lastWatchedAtMillis }
            .compactMap { cp in liveById[cp.dramaId] ?? snapshots[cp.dramaId] }
    }

    public func favoriteDramas(from liveCatalog: [Drama] = []) -> [Drama] {
        let liveById = Dictionary(uniqueKeysWithValues: liveCatalog.map { ($0.id, $0) })
        let snapshots = loadSnapshots()
        let checkpoints = loadCheckpoints()
        return favoriteIDSet()
            .compactMap { id in liveById[id] ?? snapshots[id] }
            .sorted { lhs, rhs in
                let lt = checkpoints[lhs.id]?.lastWatchedAtMillis ?? 0
                let rt = checkpoints[rhs.id]?.lastWatchedAtMillis ?? 0
                if lt != rt { return lt > rt }
                return lhs.title < rhs.title
            }
    }

    public func clearAllLocalData() {
        defaults.removeObject(forKey: Keys.favoriteIDs)
        defaults.removeObject(forKey: Keys.dramaSnapshots)
        defaults.removeObject(forKey: Keys.watchCheckpoints)
    }

    private func favoriteIDSet() -> Set<String> {
        Set(defaults.stringArray(forKey: Keys.favoriteIDs) ?? [])
    }

    private func loadSnapshots() -> [String: Drama] {
        guard let data = defaults.data(forKey: Keys.dramaSnapshots),
              let decoded = try? JSONDecoder().decode([String: Drama].self, from: data) else {
            return [:]
        }
        return decoded
    }

    private func loadCheckpoints() -> [String: WatchCheckpoint] {
        guard let data = defaults.data(forKey: Keys.watchCheckpoints),
              let decoded = try? JSONDecoder().decode([String: WatchCheckpoint].self, from: data) else {
            return [:]
        }
        return decoded
    }
}
