import Foundation

enum LayerAction: String, Identifiable {
    case copy, paste, duplicate, bringToFront, bringForward, sendBackward, sendToBack, group, ungroup, flipH, flipV, lock, unlock, hide, show, delete
    var id: Self { self }
    var title: String { tr("editor.context.\(rawValue)") }

    static func available(_ model: EditorModel) -> [[LayerAction]] {
        guard !model.doc.selection.isEmpty else { return [[.paste]] }
        var arrange: [LayerAction] = []
        if model.doc.selection.count > 1 { arrange.append(.group) }
        if model.single?.type == "group" { arrange.append(.ungroup) }
        var flip: [LayerAction] = [.flipH, .flipV]
        if let one = model.single { flip += [one.locked ? .unlock : .lock, one.visible ? .hide : .show] }
        return [[.copy, .paste, .duplicate], [.bringToFront, .bringForward, .sendBackward, .sendToBack], arrange, flip, [.delete]].filter { !$0.isEmpty }
    }

    func enabled(_ model: EditorModel) -> Bool { self != .paste || model.doc.canPaste }

    func run(_ m: EditorModel) {
        func move(_ d: Int) { m.perform("move", ["delta": JSONValue(d)]) }
        switch self {
        case .bringToFront: move(100_000)
        case .bringForward: move(1)
        case .sendBackward: move(-1)
        case .sendToBack: move(-100_000)
        case .flipH: m.perform("flip", ["axis": "flipX"])
        case .flipV: m.perform("flip", ["axis": "flipY"])
        case .lock: if let l = m.single { m.edit(l.id, "locked", true) }
        case .unlock: if let l = m.single { m.edit(l.id, "locked", false) }
        case .hide: if let l = m.single { m.edit(l.id, "visible", false) }
        case .show: if let l = m.single { m.edit(l.id, "visible", true) }
        default: m.perform(rawValue)
        }
    }
}
