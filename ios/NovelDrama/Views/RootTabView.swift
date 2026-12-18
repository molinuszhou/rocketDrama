import SwiftUI

public struct RootTabView: View {
    @EnvironmentObject private var viewModel: AppViewModel

    public init() {}

    public var body: some View {
        ZStack {
            NovelDramaTheme.background.ignoresSafeArea()

            if viewModel.isStartingUp {
                startupLoadingScreen
            } else {
                VStack(spacing: 0) {
                    ZStack {
                        switch viewModel.activeTab {
                        case .home:
                            HomeDiscoverView()
                        case .theater:
                            TheaterView()
                        case .rewards:
                            RewardsComingSoonView()
                        case .profile:
                            ProfileView()
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                    bottomNavigationBar
                }
            }

            if let toast = viewModel.toastMessage {
                VStack {
                    Spacer()
                    Text(toast)
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(
                            Capsule()
                                .fill(NovelDramaTheme.surface.opacity(0.96))
                        )
                        .overlay(
                            Capsule()
                                .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                        )
                        .padding(.bottom, 86)
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .sheet(isPresented: $viewModel.isSearchPresented) {
            SearchView()
                .environmentObject(viewModel)
        }
        .sheet(item: $viewModel.regionPreviewDrama) { drama in
            RegionDramaPreviewSheet(drama: drama)
                .environmentObject(viewModel)
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $viewModel.isSupportedRegionsSheetPresented) {
            SupportedRegionsSheet()
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $viewModel.isSettingsSheetPresented) {
            SettingsSheetView()
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $viewModel.isLanguageSheetPresented) {
            LanguagePickerSheet()
                .environmentObject(viewModel)
        }
        .sheet(item: $viewModel.legalDocumentSheet) { doc in
            LegalWebViewSheet(item: doc)
                .environmentObject(viewModel)
        }
        .fullScreenCover(item: $viewModel.activePlayerSession) { session in
            DramaPlayerView(session: session)
                .environmentObject(viewModel)
        }
        .alert(item: $viewModel.serviceAlert) { alert in
            if let retry = alert.retryAction {
                return Alert(
                    title: Text(alert.title),
                    message: Text(alert.message),
                    primaryButton: .default(Text(viewModel.t("retry")), action: retry),
                    secondaryButton: .cancel(Text(viewModel.t("back")))
                )
            } else {
                return Alert(
                    title: Text(alert.title),
                    message: Text(alert.message),
                    dismissButton: .default(Text(viewModel.t("got_it")))
                )
            }
        }
        .preferredColorScheme(.dark)
    }

    private var startupLoadingScreen: some View {
        VStack(spacing: 16) {
            Spacer()
            NovelDramaLogoMark()
            ProgressView(value: viewModel.startupProgress)
                .tint(NovelDramaTheme.accent)
                .frame(width: 180)
            Text(viewModel.t("catalog_loading_hint"))
                .font(.system(size: 13))
                .foregroundColor(NovelDramaTheme.textMuted)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 36)
            Spacer()
        }
    }

    private var bottomNavigationBar: some View {
        HStack(spacing: 0) {
            ForEach(MainTab.allCases, id: \.self) { tab in
                let selected = viewModel.activeTab == tab
                Button {
                    viewModel.activeTab = tab
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: tab.systemImage)
                            .font(.system(size: 18, weight: selected ? .bold : .medium))
                        Text(viewModel.t(tab.titleKey))
                            .font(.system(size: 11, weight: selected ? .bold : .medium))
                            .lineLimit(1)
                    }
                    .foregroundColor(selected ? NovelDramaTheme.accent : NovelDramaTheme.textMuted)
                    .frame(maxWidth: .infinity)
                    .frame(height: 60)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 6)
        .background(NovelDramaTheme.background)
        .overlay(alignment: .top) {
            Rectangle()
                .fill(NovelDramaTheme.cardStroke)
                .frame(height: 1)
        }
    }
}
