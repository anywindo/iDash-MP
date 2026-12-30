import Foundation

nonisolated struct CommandItem: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var deviceId: String
    var type: String
    var status: String
    var label: String
    var details: String
    var badge: StatusBadge
    var pending: Bool
    var kioskToggle: Bool
    var search: String
}
