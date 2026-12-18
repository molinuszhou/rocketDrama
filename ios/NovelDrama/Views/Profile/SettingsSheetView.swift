import SwiftUI
import UIKit

public struct SettingsSheetView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss

    public init() {}

    public var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                VStack(alignment: .leading, spacing: 12) {
                    Text("\(viewModel.t("app_version")): \(viewModel.configuration.appVersion) (\(viewModel.configuration.buildNumber))")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(NovelDramaTheme.textPrimary)

                    HStack {
                        Text("\(viewModel.t("user_uid")): \(viewModel.anonymousUID)")
                            .font(.system(size: 12.5))
                            .foregroundColor(NovelDramaTheme.textMuted)
                            .lineLimit(1)
                            .truncationMode(.middle)
                        Spacer()
                        Button {
                            UIPasteboard.general.string = viewModel.anonymousUID
                            viewModel.showToast(viewModel.t("copied_uid"))
                        } label: {
                            Image(systemName: "doc.on.doc")
                                .font(.system(size: 13))
                                .foregroundColor(NovelDramaTheme.accent)
                        }
                    }

                    #if DEBUG
                    Divider().background(NovelDramaTheme.cardStroke)
                    Toggle(viewModel.t("qa_simulate_region"), isOn: Binding(
                        get: { viewModel.simulateRegionRestrictedQA },
                        set: { viewModel.setSimulateRegionRestrictedQA($0) }
                    ))
                    .tint(NovelDramaTheme.accent)
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundColor(NovelDramaTheme.textPrimary)
                    #endif
                }
                .padding(16)
                .background(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(NovelDramaTheme.card)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .stroke(NovelDramaTheme.cardStroke, lineWidth: 1)
                )

                Button(viewModel.t("privacy_terms")) {
                    dismiss()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        viewModel.openPrivacyPolicy()
                    }
                }
                .buttonStyle(PrimaryAccentButtonStyle())

                Button(viewModel.t("terms_of_use")) {
                    dismiss()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        viewModel.openTermsOfUse()
                    }
                }
                .buttonStyle(SecondarySurfaceButtonStyle())

                Spacer()
            }
            .padding(20)
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("settings"))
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
        .preferredColorScheme(.dark)
    }
}

public struct LanguagePickerSheet: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss

    public init() {}

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 10) {
                    ForEach(AppLanguage.options) { option in
                        let selected = option.tag == viewModel.selectedLanguageTag
                        Button {
                            viewModel.selectLanguage(option.tag)
                        } label: {
                            HStack {
                                Text(option.label)
                                    .font(.system(size: 15, weight: selected ? .bold : .medium))
                                    .foregroundColor(selected ? NovelDramaTheme.ink : NovelDramaTheme.textPrimary)
                                Spacer()
                                if selected {
                                    Image(systemName: "checkmark")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundColor(NovelDramaTheme.ink)
                                }
                            }
                            .padding(.horizontal, 16)
                            .frame(height: 50)
                            .background(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .fill(selected ? NovelDramaTheme.accent : NovelDramaTheme.surface)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(20)
            }
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("language"))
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
        .preferredColorScheme(.dark)
    }
}
