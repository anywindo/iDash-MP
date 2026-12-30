import Foundation

nonisolated struct TemplateSummary: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var name: String
    var presetId: String
    var local: Bool
    var width: Int
    var height: Int
    var background: String
    var frame: String
    var slots: [[Double]]
    var badge: StatusBadge
    var details: String
    var search: String
    var active: Bool
    var syncMode: String
    var targets: [String]
}
