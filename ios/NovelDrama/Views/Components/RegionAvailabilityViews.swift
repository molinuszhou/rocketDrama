import SwiftUI

public struct RegionNoticeBanner: View {
    @EnvironmentObject private var viewModel: AppViewModel

    public init() {}

    public var body: some View {
        Button {
            viewModel.isSupportedRegionsSheetPresented = true
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                Text(viewModel.t("region_banner_title"))
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(NovelDramaTheme.textPrimary)
                    .multilineTextAlignment(.leading)

                Text(viewModel.t("region_banner_action"))
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundColor(NovelDramaTheme.accent)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(
                        LinearGradient(
                            colors: [Color(hex: 0x232733), NovelDramaTheme.card],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(NovelDramaTheme.accent.opacity(0.65), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }
}

public struct SupportedRegionsSheet: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss

    public init() {}

    public var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                Text(viewModel.t("supported_regions_intro"))
                    .font(.system(size: 13.5))
                    .foregroundColor(NovelDramaTheme.textMuted)

                ScrollView {
                    Text(viewModel.t("supported_regions_list"))
                        .font(.system(size: 14))
                        .lineSpacing(4)
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(14)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(NovelDramaTheme.surface)
                        )
                }

                Button(viewModel.t("got_it")) {
                    dismiss()
                }
                .buttonStyle(PrimaryAccentButtonStyle())
            }
            .padding(20)
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("supported_regions_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(viewModel.t("close")) {
                        dismiss()
                    }
                    .foregroundColor(NovelDramaTheme.textMuted)
                }
            }
        }
        .preferredColorScheme(.dark)
    }
}

public struct RegionDramaPreviewSheet: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss
    public let drama: Drama

    public init(drama: Drama) {
        self.drama = drama
    }

    public var body: some View {
        let isFav = viewModel.isFavorite(drama.id)
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .top, spacing: 14) {
                DramaPosterArtwork(drama: drama, cornerRadius: 12)
                    .frame(width: 88, height: 118)

                VStack(alignment: .leading, spacing: 6) {
                    Text(drama.title)
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .lineLimit(2)

                    let subtitleParts = [viewModel.t("episodes_count", drama.totalEpisodes)] + drama.genres.prefix(2)
                    Text(subtitleParts.joined(separator: " · "))
                        .font(.system(size: 12.5))
                        .foregroundColor(NovelDramaTheme.textMuted)

                    Spacer(minLength: 4)

                    Button {
                        viewModel.toggleFavorite(drama)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: isFav ? "star.fill" : "star")
                                .font(.system(size: 12, weight: .bold))
                            Text(isFav ? viewModel.t("saved_in_favorites") : viewModel.t("add_to_favorites"))
                                .font(.system(size: 13, weight: .bold))
                        }
                        .foregroundColor(isFav ? NovelDramaTheme.ink : NovelDramaTheme.textPrimary)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(isFav ? NovelDramaTheme.accent : NovelDramaTheme.surface)
                        )
                    }
                    .buttonStyle(.plain)
                }
                Spacer(minLength: 0)
            }

            ScrollView {
                Text(drama.synopsis.isEmpty ? viewModel.t("no_description") : drama.synopsis)
                    .font(.system(size: 13.5))
                    .lineSpacing(3)
                    .foregroundColor(NovelDramaTheme.textMuted)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxHeight: 88)

            VStack(alignment: .leading, spacing: 6) {
                Text(viewModel.t("region_dialog_title"))
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(NovelDramaTheme.accent)

                Text(viewModel.t("region_dialog_message"))
                    .font(.system(size: 12.5))
                    .lineSpacing(3)
                    .foregroundColor(NovelDramaTheme.textPrimary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(NovelDramaTheme.surface)
            )

            HStack(spacing: 10) {
                Button(viewModel.t("got_it")) {
                    dismiss()
                }
                .buttonStyle(SecondarySurfaceButtonStyle())

                Button(viewModel.t("view_supported_regions")) {
                    dismiss()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        viewModel.isSupportedRegionsSheetPresented = true
                    }
                }
                .buttonStyle(PrimaryAccentButtonStyle(cornerRadius: 16, height: 48))
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(NovelDramaTheme.card.ignoresSafeArea())
        .preferredColorScheme(.dark)
    }
}
