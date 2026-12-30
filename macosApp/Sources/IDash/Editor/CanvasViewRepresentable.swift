import SwiftUI

struct CanvasViewRepresentable: NSViewRepresentable {
    @Environment(EditorModel.self) private var model

    func makeNSView(context: Context) -> CanvasView { CanvasView(model: model) }

    func updateNSView(_ view: CanvasView, context: Context) {
        // Reading these subscribes the canvas to changes.
        _ = (model.doc, model.revision, model.zoom, model.pan, model.panTool, model.rulers, model.rulerUnit)
        view.needsDisplay = true
        view.window?.invalidateCursorRects(for: view)
    }
}
