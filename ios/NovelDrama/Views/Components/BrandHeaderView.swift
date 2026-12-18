import SwiftUI

public struct BrandHeaderView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    public var includeSearch: Bool = true
    public var overlayOnVideo: Bool = false

    public init(includeSearch: Bool = true, overlayOnVideo: Bool = false) {
        self.includeSearch = includeSearch
        self.overlayOnVideo = overlayOnVideo
    }

    public var body: some View {
        HStack {
            NovelDramaLogoMark()
            Spacer()
            if includeSearch {
                Button {
                    viewModel.isSearchPresented = true
                } label: {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .frame(width: 40, height: 40)
                        .background(
                            Circle()
                                .fill(Color(hex: 0x171A23, opacity: overlayOnVideo ? 0.72 : 0.92))
                        )
                        .overlay(
                            Circle()
                                .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                        )
                }
                .accessibilityLabel(viewModel.t("search"))
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(
            Group {
                if overlayOnVideo {
                    LinearGradient(
                        colors: [NovelDramaTheme.background.opacity(0.85), Color.clear],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                } else {
                    NovelDramaTheme.background
                }
            }
        )
    }
}
