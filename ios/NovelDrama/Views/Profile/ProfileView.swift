import SwiftUI

public struct ProfileView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @State private var collectionKind: CollectionKind? = nil

    public enum CollectionKind: Identifiable {
        case history
        case favorites
        public var id: Int { self == .history ? 0 : 1 }
    }

    public init() {}

    public var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                BrandHeaderView(includeSearch: false)

                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        profileHeroCard

                        let watched = viewModel.recentWatchedDramas()
                        sectionHeader(
                            title: viewModel.t("continue_watching"),
                            subtitle: viewModel.t("home_subtitle"),
                            showAllLabel: watched.count > 3 ? viewModel.t("all_history") : nil
                        ) {
                            collectionKind = .history
                        }

                        if watched.isEmpty {
                            inlineNotice(viewModel.t("watch_history_empty"))
                        } else {
                            VStack(spacing: 10) {
                                ForEach(watched.prefix(3)) { drama in
                                    historyRow(drama)
                                }
                            }
                        }

                        let favorites = viewModel.favoriteDramas()
                        sectionHeader(
                            title: viewModel.t("my_favorites"),
                            subtitle: viewModel.t("favorites_subtitle"),
                            showAllLabel: favorites.count > 3 ? viewModel.t("all_favorites") : nil
                        ) {
                            collectionKind = .favorites
                        }

                        if favorites.isEmpty {
                            inlineNotice(viewModel.t("favorites_empty"))
                        } else {
                            VStack(spacing: 10) {
                                ForEach(favorites.prefix(3)) { drama in
                                    favoriteRow(drama)
                                }
                            }
                        }

                        Text(viewModel.t("other_settings"))
                            .font(.system(size: 18, weight: .bold))
                            .foregroundColor(NovelDramaTheme.textPrimary)
                            .padding(.top, 4)

                        VStack(spacing: 8) {
                            settingsRow(title: viewModel.t("settings"), detail: viewModel.t("privacy_terms")) {
                                viewModel.isSettingsSheetPresented = true
                            }
                            settingsRow(title: viewModel.t("language"), detail: AppLanguage.label(for: viewModel.selectedLanguageTag)) {
                                viewModel.isLanguageSheetPresented = true
                            }
                            settingsRow(title: viewModel.t("view_supported_regions"), detail: "\(RegionLicensingCatalog.supportedRegionCodes.count)") {
                                viewModel.isSupportedRegionsSheetPresented = true
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                    .padding(.bottom, 28)
                }
            }
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationDestination(item: $collectionKind) { kind in
                CollectionListView(showFavorites: kind == .favorites)
            }
        }
    }

    private var profileHeroCard: some View {
        HStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(NovelDramaTheme.accentGradient)
                    .frame(width: 52, height: 52)
                Image(systemName: "play.fill")
                    .font(.system(size: 20, weight: .black))
                    .foregroundColor(NovelDramaTheme.ink)
                    .offset(x: 1)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(viewModel.t("brand_name"))
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(NovelDramaTheme.textPrimary)
                Text(viewModel.t("profile_subtitle"))
                    .font(.system(size: 13))
                    .foregroundColor(NovelDramaTheme.textMuted)
            }
            Spacer()
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(NovelDramaTheme.heroCardGradient)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
        )
    }

    private func sectionHeader(
        title: String,
        subtitle: String,
        showAllLabel: String?,
        onShowAll: @escaping () -> Void
    ) -> some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                    .font(.system(size: 19, weight: .bold))
                    .foregroundColor(NovelDramaTheme.textPrimary)
                if !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 12.5))
                        .foregroundColor(NovelDramaTheme.textMuted)
                }
            }
            Spacer()
            if let showAllLabel {
                Button("\(showAllLabel) ›", action: onShowAll)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(NovelDramaTheme.textPrimary)
            }
        }
    }

    private func inlineNotice(_ message: String) -> some View {
        Text(message)
            .font(.system(size: 13.5))
            .foregroundColor(NovelDramaTheme.textMuted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(NovelDramaTheme.card)
            )
    }

    private func historyRow(_ drama: Drama) -> some View {
        let cp = viewModel.checkpoint(for: drama.id)
        let ep = (cp?.episodeIndex ?? 0) + 1
        return libraryRow(
            drama: drama,
            subtitle: viewModel.t("episode_progress", ep, drama.totalEpisodes)
        ) {
            viewModel.openDrama(
                drama,
                startEpisodeIndex: cp?.episodeIndex ?? 0,
                resumeSeconds: cp?.positionSeconds ?? 0
            )
        }
    }

    private func favoriteRow(_ drama: Drama) -> some View {
        libraryRow(
            drama: drama,
            subtitle: viewModel.t("episodes_count", drama.totalEpisodes)
        ) {
            viewModel.openDrama(drama)
        }
    }

    private func libraryRow(drama: Drama, subtitle: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                DramaPosterArtwork(drama: drama, cornerRadius: 10)
                    .frame(width: 56, height: 74)

                VStack(alignment: .leading, spacing: 5) {
                    Text(drama.title)
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .lineLimit(1)
                    Text(subtitle)
                        .font(.system(size: 12.5))
                        .foregroundColor(NovelDramaTheme.textMuted)
                }
                Spacer()
                Text(viewModel.t("watch_now"))
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundColor(NovelDramaTheme.accent)
            }
            .padding(10)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(NovelDramaTheme.card)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }

    private func settingsRow(title: String, detail: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Text(title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundColor(NovelDramaTheme.textPrimary)
                Spacer()
                Text("\(detail)  ›")
                    .font(.system(size: 13.5))
                    .foregroundColor(NovelDramaTheme.textMuted)
            }
            .padding(.horizontal, 16)
            .frame(height: 52)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(NovelDramaTheme.card)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }
}
