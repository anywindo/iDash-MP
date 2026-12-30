import SwiftUI

struct EditorView: View {
    @Environment(EditorModel.self) private var model
    @State private var showInspector = true

    var body: some View {
        @Bindable var model = model
        NavigationSplitView {
            EditorSidebar()
                .navigationSplitViewColumnWidth(min: 260, ideal: 290, max: 380)
                .disabled(!model.canAct)
        } detail: {
            Group {
                if let error = model.error {
                    ErrorView(message: error, retry: model.load)
                } else if model.loaded {
                    HStack(spacing: 0) {
                        ToolRail().disabled(!model.canAct)
                        Divider()
                        VStack(spacing: 0) {
                            CanvasViewRepresentable()
                            Divider()
                            CanvasBar().disabled(!model.canAct)
                        }
                    }
                } else {
                    ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .frame(minWidth: 340, maxWidth: .infinity, maxHeight: .infinity)
            .inspector(isPresented: $showInspector) {
                InspectorPanel()
                    .inspectorColumnWidth(min: 280, ideal: 310, max: 400)
                    .disabled(!model.canAct)
            }
        }
        .overlay {
            if model.working {
                ProgressView().padding(18).glassEffect(in: .rect(cornerRadius: 14))
            }
        }
        .navigationTitle(model.doc.name)
        .navigationSubtitle("\(tr(model.isLocal ? "editor.toolbar.scopeLocal" : "editor.toolbar.scopeCloud")) · \(tr(model.doc.dirty ? "editor.toolbar.unsaved" : "editor.toolbar.saved"))")
        .toolbar { EditorToolbar(model: model, showInspector: $showInspector) }
        .sheet(isPresented: Binding { model.showWizard && model.loaded } set: { model.showWizard = $0 }) {
            CreationWizard().environment(model).environment(model.app)
        }
        .sheet(item: $model.editingText) { TextEditSheet(layer: $0).environment(model).environment(model.app) }
        .alert(tr("editor.saveModal.title"), isPresented: $model.showSaved) {
            if model.isLocal { Button(tr("editor.saveModal.syncKiosk"), action: model.syncKiosks) }
            Button(tr("editor.saveModal.templateList"), action: model.leave)
            Button(tr("editor.saveModal.continueEdit"), role: .cancel) {}
        } message: {
            Text(tr(model.isLocal ? "editor.saveModal.localBody" : "editor.saveModal.cloudBody"))
        }
    }
}
