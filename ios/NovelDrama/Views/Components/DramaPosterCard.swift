import SwiftUI

public struct DramaPosterArtwork: View {
    public let drama: Drama
    public var cornerRadius: CGFloat = 16

    public init(drama: Drama, cornerRadius: CGFloat = 16) {
        self.drama = drama
        self.cornerRadius = cornerRadius
    }

    public var body: some View {
        ZStack {
            fallbackPoster
            if let coverURL = drama.coverURL {
                AsyncImage(url: coverURL) { phase in
                    switch phase {
                    case .success(let image):
                        image
                            .resizable()
                            .scaledToFill()
                    default:
                        fallbackPoster
                    }
                }
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
    }

    private var fallbackPoster: some View {
        ZStack(alignment: .bottomLeading) {
            LinearGradient(
                colors: [
                    Color(hex: drama.accentHex, opacity: 0.32),
                    NovelDramaTheme.cardElevated,
                    NovelDramaTheme.background
                ],
                startPoint: .topTrailing,
                endPoint: .bottomLeading
            )
            VStack(alignment: .leading, spacing: 6) {
                Spacer()
                Image(systemName: "film")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundColor(Color(hex: drama.accentHex, opacity: 0.85))
                Text(drama.title)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(NovelDramaTheme.textPrimary.opacity(0.9))
                    .lineLimit(2)
            }
            .padding(12)
        }
    }
}

public struct DramaPosterCard: View {
    @EnvironmentObject private var viewModel: AppViewModel
    public let drama: Drama
    public var rankBadge: Int? = nil

    public init(drama: Drama, rankBadge: Int? = nil) {
        self.drama = drama
        self.rankBadge = rankBadge
    }

    public var body: some View {
        Button {
            viewModel.openDrama(drama)
        } label: {
            VStack(alignment: .leading, spacing: 8) {
                ZStack(alignment: .topLeading) {
                    DramaPosterArtwork(drama: drama, cornerRadius: 16)
                        .aspectRatio(3.0 / 4.0, contentMode: .fill)
                        .overlay(
                            LinearGradient(
                                colors: [Color.clear, Color.black.opacity(0.75)],
                                startPoint: .center,
                                endPoint: .bottom
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 16, style: .continuous)
                                .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                        )
                        .overlay(alignment: .bottomLeading) {
                            Text(viewModel.t("episodes_count", drama.totalEpisodes))
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(NovelDramaTheme.textPrimary)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(
                                    Capsule()
                                        .fill(Color.black.opacity(0.65))
                                )
                                .padding(8)
                        }

                    if let rank = rankBadge, rank <= 3 {
                        Text("TOP \(rank)")
                            .font(.system(size: 10, weight: .black))
                            .foregroundColor(NovelDramaTheme.ink)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(
                                Capsule()
                                    .fill(rank == 1 ? NovelDramaTheme.accent : NovelDramaTheme.gold)
                            )
                            .padding(8)
                    }
                }

                VStack(alignment: .leading, spacing: 3) {
                    Text(drama.title)
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)

                    if !drama.genres.isEmpty {
                        Text(drama.genres.prefix(2).joined(separator: " · "))
                            .font(.system(size: 11.5))
                            .foregroundColor(NovelDramaTheme.textMuted)
                            .lineLimit(1)
                    }
                }
            }
        }
        .buttonStyle(.plain)
    }
}
