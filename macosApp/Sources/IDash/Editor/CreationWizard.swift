import SwiftUI

struct CreationWizard: View {
    @Environment(EditorModel.self) private var model
    @State private var quick = false
    @State private var name = ""
    @State private var about = ""
    @State private var tags = ""
    @State private var theme = "General"
    @State private var style = "Light"
    @State private var frame = ""
    @State private var size = (0, 0)
    @State private var slots: [[Double]] = []
    @State private var analyzing = false
    @State private var status: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(tr(quick ? "editor.wizard.titleQuick" : "editor.wizard.titleNew"))
                .font(.headline)
                .padding([.horizontal, .top], 20)
            if quick {
                Form {
                    Section {
                        TextRow(label: tr("editor.wizard.name"), text: $name, prompt: tr("editor.wizard.namePlaceholder"), limit: 120)
                        TextRow(label: tr("editor.wizard.description"), text: $about, prompt: tr("editor.wizard.descriptionPlaceholder"), limit: 1000, multiline: true)
                        ThemePickers(theme: $theme, style: $style)
                        TextRow(label: tr("editor.wizard.tags"), text: $tags, prompt: tr("editor.wizard.tagsPlaceholder"))
                    }
                    Section(tr("editor.wizard.frameImage")) {
                        if analyzing {
                            HStack(spacing: 8) { ProgressView().controlSize(.small); Hint(tr("editor.wizard.analyzing")) }
                        } else if frame.isEmpty {
                            WizardChoice(title: tr("mobile.pickFrame"), detail: tr("editor.wizard.dropHint"), symbol: "square.and.arrow.up", boxed: false, action: pick)
                        } else {
                            TemplatePreview(width: size.0, height: size.1, frame: model.resolve(frame), slots: slots)
                            Button(tr("editor.wizard.removeFrame"), role: .destructive) {
                                frame = ""; size = (0, 0); slots = []; status = nil
                            }
                        }
                        if let status { Hint(status) }
                    }
                }
                .formStyle(.grouped)
                .scrollContentBackground(.hidden)
                .frame(height: 480)
                .dropDestination(for: URL.self) { urls, _ in
                    guard let url = urls.first, url.isFileURL, !analyzing else { return false }
                    analyze(url)
                    return true
                }
            } else {
                VStack(spacing: 12) {
                    WizardChoice(title: tr("editor.wizard.quickMode"), detail: tr("editor.wizard.quickModeDesc"), symbol: "wand.and.stars", prominent: true) { quick = true }
                    WizardChoice(title: tr("editor.wizard.fullEditor"), detail: tr("editor.wizard.fullEditorDesc"), symbol: "pencil.and.ruler", action: openFull)
                }
                .padding([.horizontal, .top], 20)
            }
            HStack {
                if quick {
                    Button(tr("editor.wizard.back")) { quick = false }
                    Button(tr("editor.wizard.openFull"), action: openFull).disabled(analyzing)
                }
                Spacer()
                Button(tr("editor.wizard.close"), role: .cancel) { model.showWizard = false }.keyboardShortcut(.cancelAction)
                if quick {
                    Button(tr("editor.wizard.save"), action: save)
                        .keyboardShortcut(.defaultAction)
                        .buttonStyle(.borderedProminent)
                        .disabled(analyzing)
                }
            }
            .padding(20)
        }
        .frame(width: 560)
    }

    private func create() {
        var args: JSONObject = ["name": .string(name), "description": .string(about), "tags": .string(tags),
                                "theme": .string(theme), "style": .string(style), "width": JSONValue(size.0), "height": JSONValue(size.1)]
        if !frame.isEmpty { args["frame"] = .string(frame) }
        model.perform("create", args)
        model.showWizard = false
    }

    private func openFull() {
        if name.isEmpty && about.isEmpty && frame.isEmpty && tags.isEmpty && theme == "General" && style == "Light" {
            model.perform("create", ["blank": true])
            model.showWizard = false
        } else {
            create()
        }
    }

    private func save() {
        if name.isBlank { status = tr("editor.toast.wizardNeedName") }
        else if frame.isEmpty { status = tr("editor.toast.wizardNeedFrame") }
        else if slots.isEmpty { status = tr("editor.toast.wizardNeedAdvanced") }
        else { create(); model.save(sync: false) }
    }

    private func pick() {
        Task { if let url = await Desktop.pickImage() { analyze(url) } }
    }

    private func analyze(_ url: URL) {
        analyzing = true
        status = nil
        Task {
            defer { analyzing = false }
            do {
                let image = try await model.importImage(url)
                let (w, h) = model.wizardSize(image.width, image.height)
                let found = try await model.detect(image.src, w, h)
                frame = image.src; size = (w, h); slots = found.slots; status = found.status
            } catch {
                status = tr("editor.toast.wizardAnalyzeFailed")
            }
        }
    }
}
