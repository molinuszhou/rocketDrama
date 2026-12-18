import SwiftUI

public struct CollectionListView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    public let showFavorites: Bool

    public init(showFavorites: Bool) {
        self.showFavorites = showFavorites
    }

    public var body: some View {
        let items = showFavorites ? viewModel.favoriteDramas() : viewModel.recentWatchedDramas()
        ScrollView {
            if items.isEmpty {
                Text(viewModel.t(showFavorites ? "favorites_empty" : "watch_history_empty"))
                    .font(.system(size: 14))
                    .foregroundColor(NovelDramaTheme.textMuted)
                    .frame(maxWidth: .infinity)
                    .padding(32)
            } else {
                LazyVStack(spacing: 12) {
                    ForEach(items) { drama in
                        let cp = viewModel.checkpoint(for: drama.id)
                        Button {
                            if showFavorites {
                                viewModel.openDrama(drama)
                            } else {
                                viewModel.openDrama(
                                    drama,
                                    startEpisodeIndex: cp?.episodeIndex ?? 0,
                                    resumeSeconds: cp?.positionSeconds ?? 0
                                )
                            }
                        } label: {
                            HStack(spacing: 12) {
                                DramaPosterArtwork(drama: drama, cornerRadius: 12)
                                    .frame(width: 72, height: 96)

                                VStack(alignment: .leading, spacing: 6) {
                                    Text(drama.title)
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundColor(NovelDramaTheme.textPrimary)
                                        .lineLimit(2)

                                    if showFavorites {
                                        Text(viewModel.t("episodes_count", drama.totalEpisodes))
                                            .font(.system(size: 12.5))
                                            .foregroundColor(NovelDramaTheme.textMuted)
                                    } else {
                                        let ep = (cp?.episodeIndex ?? 0) + 1
                                        Text(viewModel.t("episode_progress", ep, drama.totalEpisodes))
                                            .font(.system(size: 12.5))
                                            .foregroundColor(NovelDramaTheme.textMuted)
                                    }

                                    Text(viewModel.t("watch_now"))
                                        .font(.system(size: 13, weight: .bold))
                                        .foregroundColor(NovelDramaTheme.accent)
                                }
                                Spacer()
                            }
                            .padding(10)
                            .background(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .fill(NovelDramaTheme.card)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
        }
        .background(NovelDramaTheme.background.ignoresSafeArea())
        .navigationTitle(viewModel.t(showFavorites ? "my_favorites" : "continue_watching"))
        .navigationBarTitleDisplayMode(.inline)
        .preferredColorScheme(.dark)
    }
}
