import SwiftUI

public struct HomeDiscoverView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @State private var selectedDramaIndex: Int = 0

    private let gridColumns = [
        GridItem(.flexible(), spacing: 12),
        GridItem(.flexible(), spacing: 12)
    ]

    public init() {}

    public var body: some View {
        ZStack(alignment: .top) {
            NovelDramaTheme.background.ignoresSafeArea()

            if viewModel.catalogItems.isEmpty {
                VStack(spacing: 0) {
                    BrandHeaderView(includeSearch: true)
                    Spacer()
                    loadingSkeletonCard
                        .padding(.horizontal, 20)
                    Spacer()
                }
            } else if viewModel.isRegionUnsupported {
                VStack(spacing: 0) {
                    BrandHeaderView(includeSearch: true)
                    ScrollView {
                        VStack(alignment: .leading, spacing: 14) {
                            RegionNoticeBanner()

                            VStack(alignment: .leading, spacing: 4) {
                                Text(viewModel.t("recommended"))
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundColor(NovelDramaTheme.textPrimary)
                                Text(viewModel.t("region_preview_badge"))
                                    .font(.system(size: 12.5))
                                    .foregroundColor(NovelDramaTheme.textMuted)
                            }

                            LazyVGrid(columns: gridColumns, spacing: 16) {
                                ForEach(Array(viewModel.catalogItems.enumerated()), id: \.element.id) { index, drama in
                                    DramaPosterCard(drama: drama, rankBadge: index + 1)
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.top, 8)
                        .padding(.bottom, 24)
                    }
                }
            } else {
                verticalFeedStage
            }
        }
    }

    private var verticalFeedStage: some View {
        ZStack(alignment: .top) {
            GeometryReader { proxy in
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVStack(spacing: 0) {
                        ForEach(Array(viewModel.catalogItems.enumerated()), id: \.element.id) { index, drama in
                            featuredSlide(drama: drama, index: index)
                                .frame(width: proxy.size.width, height: proxy.size.height)
                        }
                    }
                }
            }
            BrandHeaderView(includeSearch: true, overlayOnVideo: true)
        }
    }

    private func featuredSlide(drama: Drama, index: Int) -> some View {
        let isFav = viewModel.isFavorite(drama.id)
        return ZStack(alignment: .bottom) {
            DramaPosterArtwork(drama: drama, cornerRadius: 0)
                .ignoresSafeArea(edges: .top)

            LinearGradient(
                colors: [
                    Color.black.opacity(0.25),
                    Color.clear,
                    Color.black.opacity(0.45),
                    NovelDramaTheme.background.opacity(0.96)
                ],
                startPoint: .top,
                endPoint: .bottom
            )

            VStack(alignment: .leading, spacing: 10) {
                if !viewModel.isLiveSDKActive {
                    Text(viewModel.t("preview_mode_banner"))
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(NovelDramaTheme.gold)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Capsule().fill(Color.black.opacity(0.6)))
                }

                if index < 3 {
                    Text("TOP \(index + 1) · \(drama.genres.first ?? viewModel.t("recommended"))")
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(NovelDramaTheme.ink)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(Capsule().fill(NovelDramaTheme.accent))
                }

                Text(drama.title)
                    .font(.system(size: 24, weight: .bold))
                    .foregroundColor(NovelDramaTheme.textPrimary)
                    .lineLimit(2)

                Text(drama.synopsis.isEmpty ? viewModel.t("no_description") : drama.synopsis)
                    .font(.system(size: 13.5))
                    .foregroundColor(NovelDramaTheme.textPrimary.opacity(0.84))
                    .lineLimit(2)

                HStack(spacing: 10) {
                    Button {
                        viewModel.openDrama(drama)
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "play.fill")
                                .font(.system(size: 13, weight: .black))
                            Text(viewModel.t("discover_all_episodes", drama.totalEpisodes))
                        }
                    }
                    .buttonStyle(PrimaryAccentButtonStyle(cornerRadius: 22, height: 46))

                    Button {
                        viewModel.toggleFavorite(drama)
                    } label: {
                        VStack(spacing: 2) {
                            Image(systemName: isFav ? "heart.fill" : "heart")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundColor(isFav ? NovelDramaTheme.coral : NovelDramaTheme.textPrimary)
                            Text(viewModel.t("favorite"))
                                .font(.system(size: 10, weight: .medium))
                                .foregroundColor(NovelDramaTheme.textMuted)
                        }
                        .frame(width: 58, height: 46)
                        .background(
                            RoundedRectangle(cornerRadius: 18, style: .continuous)
                                .fill(NovelDramaTheme.surface.opacity(0.92))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 18, style: .continuous)
                                .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 4)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 22)
        }
    }

    private var loadingSkeletonCard: some View {
        VStack(spacing: 12) {
            ProgressView()
                .tint(NovelDramaTheme.accent)
                .scaleEffect(1.2)
            Text(viewModel.t("catalog_loading"))
                .font(.system(size: 17, weight: .bold))
                .foregroundColor(NovelDramaTheme.textPrimary)
            Text(viewModel.t("catalog_loading_hint"))
                .font(.system(size: 13))
                .foregroundColor(NovelDramaTheme.textMuted)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 28)
        .padding(.horizontal, 16)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(NovelDramaTheme.card)
        )
    }
}
