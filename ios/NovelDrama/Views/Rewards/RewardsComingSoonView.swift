import SwiftUI

/// Static "Coming Soon" placeholder tab matching the pure short-drama white-label spec.
/// Contains zero active promotions, rewards, ads, or payout logic.
public struct RewardsComingSoonView: View {
    @EnvironmentObject private var viewModel: AppViewModel

    public init() {}

    public var body: some View {
        VStack(spacing: 0) {
            BrandHeaderView(includeSearch: false)

            ScrollView {
                VStack(spacing: 0) {
                    Spacer(minLength: 32)

                    VStack(spacing: 16) {
                        ZStack {
                            Circle()
                                .fill(NovelDramaTheme.surface)
                                .frame(width: 76, height: 76)
                                .overlay(
                                    Circle()
                                        .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                                )
                            Image(systemName: "gift.fill")
                                .font(.system(size: 32, weight: .semibold))
                                .foregroundColor(NovelDramaTheme.accent)
                        }
                        .padding(.bottom, 4)

                        Text(viewModel.t("rewards_coming_soon_badge"))
                            .font(.system(size: 11, weight: .bold))
                            .tracking(0.9)
                            .foregroundColor(NovelDramaTheme.ink)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(Capsule().fill(NovelDramaTheme.accentGradient))

                        Text(viewModel.t("rewards_coming_soon_title"))
                            .font(.system(size: 21, weight: .bold))
                            .foregroundColor(NovelDramaTheme.textPrimary)
                            .multilineTextAlignment(.center)

                        Text(viewModel.t("rewards_coming_soon_desc"))
                            .font(.system(size: 14))
                            .lineSpacing(4)
                            .foregroundColor(NovelDramaTheme.textMuted)
                            .multilineTextAlignment(.center)
                            .padding(.bottom, 10)

                        Button(viewModel.t("rewards_coming_soon_cta")) {
                            viewModel.activeTab = .theater
                        }
                        .buttonStyle(PrimaryAccentButtonStyle())
                    }
                    .padding(.horizontal, 24)
                    .padding(.vertical, 32)
                    .background(
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .fill(NovelDramaTheme.heroCardGradient)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                    )
                    .padding(.horizontal, 16)
                }
            }
        }
        .background(NovelDramaTheme.background.ignoresSafeArea())
    }
}
