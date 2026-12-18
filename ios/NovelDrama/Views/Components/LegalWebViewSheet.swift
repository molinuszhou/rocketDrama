import SwiftUI
import WebKit

private struct LegalWebViewRepresentable: UIViewRepresentable {
    let url: URL
    @Binding var isLoading: Bool

    func makeCoordinator() -> Coordinator {
        Coordinator(isLoading: $isLoading)
    }

    func makeUIView(context: Context) -> WKWebView {
        let webView = WKWebView()
        webView.navigationDelegate = context.coordinator
        webView.isOpaque = false
        webView.backgroundColor = UIColor(NovelDramaTheme.background)
        webView.scrollView.backgroundColor = UIColor(NovelDramaTheme.background)
        webView.load(URLRequest(url: url))
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    final class Coordinator: NSObject, WKNavigationDelegate {
        @Binding var isLoading: Bool

        init(isLoading: Binding<Bool>) {
            self._isLoading = isLoading
        }

        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
            isLoading = true
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            isLoading = false
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
            isLoading = false
        }
    }
}

public struct LegalWebViewSheet: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.openURL) private var openURL
    @State private var isLoading: Bool = true
    public let item: LegalDocumentItem

    public init(item: LegalDocumentItem) {
        self.item = item
    }

    public var body: some View {
        NavigationStack {
            ZStack {
                NovelDramaTheme.background.ignoresSafeArea()
                LegalWebViewRepresentable(url: item.url, isLoading: $isLoading)
                if isLoading {
                    ProgressView()
                        .tint(NovelDramaTheme.accent)
                        .scaleEffect(1.2)
                }
            }
            .navigationTitle(item.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button(viewModel.t("close")) {
                        viewModel.legalDocumentSheet = nil
                    }
                    .foregroundColor(NovelDramaTheme.textPrimary)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(viewModel.t("open_in_browser")) {
                        openURL(item.url)
                    }
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(NovelDramaTheme.accent)
                }
            }
            .toolbarBackground(NovelDramaTheme.card, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
        }
        .preferredColorScheme(.dark)
    }
}
