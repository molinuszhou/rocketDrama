import SwiftUI

public struct TheaterView: View {
    @EnvironmentObject private var viewModel: AppViewModel

    private let gridColumns = [
        GridItem(.flexible(), spacing: 12),
        GridItem(.flexible(), spacing: 12)
    ]

    public init() {}

    public var body: some View {
        VStack(spacing: 0) {
            BrandHeaderView(includeSearch: true)
            categoryFilterRail

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if viewModel.isRegionUnsupported {
                        RegionNoticeBanner()
                    }

                    let recentWatched = Array(viewModel.recentWatchedDramas().prefix(6))
                    if !recentWatched.isEmpty && viewModel.selectedCategoryId == nil {
                        continueWatchingSection(items: recentWatched)
                    }

                    sectionHeader(
                        title: viewModel.t("all_dramas"),
                        subtitle: viewModel.t("discover_subtitle")
                    )

                    let displayed = viewModel.displayedTheaterDramas()
                    if displayed.isEmpty && viewModel.isLoadingCatalog {
                        ProgressView()
                            .tint(NovelDramaTheme.accent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 36)
                    } else {
                        LazyVGrid(columns: gridColumns, spacing: 16) {
                            ForEach(Array(displayed.enumerated()), id: \.element.id) { index, drama in
                                DramaPosterCard(drama: drama, rankBadge: index + 1)
                                    .onAppear {
                                        if index >= displayed.count - 4 {
                                            Task { await viewModel.loadNextCatalogPageIfNeeded() }
                                        }
                                    }
                            }
                        }
                    }

                    if viewModel.hasMorePages {
                        HStack(spacing: 10) {
                            ProgressView()
                                .tint(NovelDramaTheme.accent)
                            Text(viewModel.t("catalog_loading"))
                                .font(.system(size: 12))
                                .foregroundColor(NovelDramaTheme.textMuted)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 24)
            }
            .refreshable {
                await viewModel.loadInitialCatalog()
            }
        }
        .background(NovelDramaTheme.background.ignoresSafeArea())
    }

    private var categoryFilterRail: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                categoryChip(title: viewModel.t("for_you"), selected: viewModel.selectedCategoryId == nil) {
                    Task { await viewModel.selectCategory(nil) }
                }
                ForEach(viewModel.categories) { category in
                    categoryChip(
                        title: category.name,
                        selected: viewModel.selectedCategoryId == category.id
                    ) {
                        Task { await viewModel.selectCategory(category) }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
        }
        .background(NovelDramaTheme.background)
    }

    private func categoryChip(title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 13, weight: selected ? .bold : .medium))
                .foregroundColor(selected ? NovelDramaTheme.ink : NovelDramaTheme.textPrimary)
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(
                    Capsule()
                        .fill(selected ? NovelDramaTheme.accent : NovelDramaTheme.surface)
                )
                .overlay(
                    Capsule()
                        .stroke(selected ? NovelDramaTheme.accent : NovelDramaTheme.cardStroke, lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }

    private func continueWatchingSection(items: [Drama]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionHeader(title: viewModel.t("continue_watching"), subtitle: "")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(items) { drama in
                        let checkpoint = viewModel.checkpoint(for: drama.id)
                        let ep = (checkpoint?.episodeIndex ?? 0) + 1
                        let total = max(1, drama.totalEpisodes)
                        let ratio = min(1.0, max(0.06, Double(ep) / Double(total)))

                        Button {
                            viewModel.openDrama(
                                drama,
                                startEpisodeIndex: checkpoint?.episodeIndex ?? 0,
                                resumeSeconds: checkpoint?.positionSeconds ?? 0
                            )
                        } label: {
                            HStack(spacing: 10) {
                                DramaPosterArtwork(drama: drama, cornerRadius: 8)
                                    .frame(width: 52, height: 70)

                                VStack(alignment: .leading, spacing: 6) {
                                    Text(drama.title)
                                        .font(.system(size: 13.5, weight: .bold))
                                        .foregroundColor(NovelDramaTheme.textPrimary)
                                        .lineLimit(1)

                                    Text(viewModel.t("episode_progress", ep, total))
                                        .font(.system(size: 11.5))
                                        .foregroundColor(NovelDramaTheme.textMuted)

                                    GeometryReader { geo in
                                        ZStack(alignment: .leading) {
                                            Capsule().fill(NovelDramaTheme.surface)
                                            Capsule()
                                                .fill(NovelDramaTheme.accent)
                                                .frame(width: geo.size.width * ratio)
                                        }
                                    }
                                    .frame(height: 4)
                                }
                                .frame(width: 136, alignment: .leading)
                            }
                            .padding(8)
                            .background(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .fill(NovelDramaTheme.card)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func sectionHeader(title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title)
                .font(.system(size: 20, weight: .bold))
                .foregroundColor(NovelDramaTheme.textPrimary)
            if !subtitle.isEmpty {
                Text(subtitle)
                    .font(.system(size: 12.5))
                    .foregroundColor(NovelDramaTheme.textMuted)
            }
        }
    }
}
