import SwiftUI

struct EditorToolbar: ToolbarContent {
    let model: EditorModel
    @Binding var showInspector: Bool

    var body: some ToolbarContent {
        ToolbarItem(placement: .navigation) {
            Button(tr("editor.toolbar.back"), systemImage: "chevron.left", action: model.requestLeave)
                .help(tr("editor.toolbar.backTitle"))
                .disabled(model.working)
        }
        ToolbarItemGroup(placement: .primaryAction) {
            Button(tr("editor.toolbar.undo"), systemImage: "arrow.uturn.backward") { model.perform("undo") }
                .help(tr("editor.toolbar.undo")).disabled(!model.canAct || !model.doc.canUndo)
            Button(tr("editor.toolbar.redo"), systemImage: "arrow.uturn.forward") { model.perform("redo") }
                .help(tr("editor.toolbar.redo")).disabled(!model.canAct || !model.doc.canRedo)
        }
        ToolbarSpacer(.fixed)
        ToolbarItem(placement: .primaryAction) {
            Menu(tr("editor.toolbar.file"), systemImage: "ellipsis") {
                if model.isLocal { Button(tr("editor.toolbar.saveAndSync"), action: model.saveAndSync) }
                Button(tr("editor.toolbar.newTemplate")) { model.showWizard = true }
                Button(tr("editor.toolbar.uploadFrame"), action: model.pickFrame)
                Divider()
                Button(tr("editor.context.paste")) { model.perform("paste") }.disabled(!model.doc.canPaste)
            }
            .menuIndicator(.hidden)
            .help(tr("editor.toolbar.file"))
            .disabled(!model.canAct)
        }
        ToolbarItem(placement: .primaryAction) {
            Button(tr("editor.toolbar.saveTemplate"), systemImage: "square.and.arrow.down", action: model.saveNow)
                .labelStyle(.titleAndIcon)
                .buttonStyle(.glassProminent)
                .disabled(!model.canAct)
        }
        ToolbarSpacer(.fixed)
        ToolbarItem(placement: .primaryAction) {
            Button(tr("editor.inspector.title"), systemImage: "sidebar.right") { showInspector.toggle() }
                .help(tr("editor.inspector.title"))
        }
    }
}
