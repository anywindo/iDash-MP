import Foundation

nonisolated struct EditorSnapshot: Codable, Hashable, Sendable {
    var id: String?
    var name: String
    var description: String
    var presetId: String
    var dpi: Int
    var width: Int
    var height: Int
    var background: String
    var frame: String
    var layers: [Layer]
    var tags: String
    var theme: String
    var colorStyle: String
    var isActive: Bool
    var syncMode: String
    var targets: [String]
    var selection: [String]
    var canUndo: Bool
    var canRedo: Bool
    var dirty: Bool
    var canPaste: Bool
    var guides: [Guide]
    var snapGuides: [Guide]
    var fits: Int
    var slotCount: Int
    var needsBake: Bool
    var devices: [Option]
}
