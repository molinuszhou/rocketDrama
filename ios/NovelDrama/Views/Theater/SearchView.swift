import SwiftUI

public struct SearchView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var queryText: String = ""
    @FocusState private var isSearchFocused: Bool

    public init() {}

    public var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                HStack(spacing: 10) {
                    Image(systemName: "magnifyingglass")
                        .foregroundColor(NovelDramaTheme.textMuted)
                    TextField(viewModel.t("search_hint"), text: $queryText)
                        .foregroundColor(NovelDramaTheme.textPrimary)
                        .focused($isSearchFocused)
                        .submitLabel(.search)
                        .onSubmit {
                            Task { await viewModel.performSearch(query: queryText) }
                        }
                    if !queryText.isEmpty {
                        Button {
                            queryText = ""
                            Task { await viewModel.performSearch(query: "") }
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundColor(NovelDramaTheme.textMuted)
                        }
                    }
                }
                .padding(.horizontal, 14)
                .frame(height: 48)
                .background(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(NovelDramaTheme.card)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                )
                .padding(.horizontal, 16)
                .padding(.top, 12)

                if viewModel.isSearching {
                    Spacer()
                    ProgressView()
                        .tint(NovelDramaTheme.accent)
                    Spacer()
                } else if viewModel.searchResults.isEmpty {
                    Spacer()
                    VStack(spacing: 10) {
                        Image(systemName: "film.stack")
                            .font(.system(size: 34))
                            .foregroundColor(NovelDramaTheme.textMuted)
                        Text(viewModel.t("search_empty"))
                            .font(.system(size: 14))
                            .foregroundColor(NovelDramaTheme.textMuted)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 32)
                    }
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(spacing: 12) {
                            ForEach(viewModel.searchResults) { drama in
                                Button {
                                    dismiss()
                                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                                        viewModel.openDrama(drama)
                                    }
                                } label: {
                                    HStack(spacing: 12) {
                                        DramaPosterArtwork(drama: drama, cornerRadius: 12)
                                            .frame(width: 84, height: 112)

                                        VStack(alignment: .leading, spacing: 6) {
                                            Text(drama.title)
                                                .font(.system(size: 16, weight: .bold))
                                                .foregroundColor(NovelDramaTheme.textPrimary)
                                                .lineLimit(2)
                                                .multilineTextAlignment(.leading)

                                            Text(viewModel.t("episodes_count", drama.totalEpisodes))
                                                .font(.system(size: 12.5))
                                                .foregroundColor(NovelDramaTheme.textMuted)

                                            if !drama.genres.isEmpty {
                                                Text(drama.genres.prefix(2).joined(separator: " · "))
                                                    .font(.system(size: 12))
                                                    .foregroundColor(NovelDramaTheme.textMuted)
                                            }

                                            Spacer(minLength: 4)

                                            Text(viewModel.t("watch_now"))
                                                .font(.system(size: 13, weight: .bold))
                                                .foregroundColor(NovelDramaTheme.accent)
                                        }
                                        Spacer(minLength: 0)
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
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 24)
                    }
                }
            }
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("search"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(viewModel.t("close")) {
                        dismiss()
                    }
                    .foregroundColor(NovelDramaTheme.accent)
                }
            }
        }
        .onAppear {
            queryText = viewModel.searchQuery
            isSearchFocused = true
            Task { await viewModel.performSearch(query: queryText) }
        }
        .onChange(of: queryText) { updated in
            Task { await viewModel.performSearch(query: updated) }
        }
        .preferredColorScheme(.dark)
    }
}
