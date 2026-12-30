import SwiftUI

struct KioskTermsSection: View {
    @Bindable var model: KioskModel

    var body: some View {
        Section {
            Toggle(tr("kioskTerms.requireAcceptance"), isOn: $model.value[flag: "termsEnabled"])
            if model.value.bool("termsEnabled") {
                TextRow(label: tr("kioskTerms.screenTitle"), text: $model.value[text: "termsTitle"], limit: 120)
                VStack(alignment: .leading, spacing: 6) {
                    Text(tr("kioskTerms.customMarkdown"))
                    TextEditor(text: $model.value[text: "customTermsMarkdown"])
                        .font(.body.monospaced())
                        .frame(minHeight: 280)
                        .accessibilityLabel(tr("kioskTerms.customMarkdown"))
                        .overlay(alignment: .topLeading) {
                            if model.value.str("customTermsMarkdown").isEmpty {
                                Text(tr("kioskTerms.markdownPlaceholder")).foregroundStyle(.tertiary).padding(.leading, 5).allowsHitTesting(false)
                            }
                        }
                        .onChange(of: model.value.str("customTermsMarkdown")) { _, text in
                            if text.count > 16_000 { model.value[text: "customTermsMarkdown"] = text.limit(16_000) }
                        }
                    Text("\(model.value.str("customTermsMarkdown").count) / 16000").font(.caption).foregroundStyle(.secondary)
                }
            }
        } header: { Text(tr("kioskTerms.sectionTitle")) } footer: { Hint(tr("kioskTerms.sectionFooter")) }
    }
}
