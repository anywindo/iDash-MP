import Foundation

nonisolated struct UsageLog: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var deviceId: String
    var type: String
    var summary: String
    var details: String
    var badge: StatusBadge
    var search: String
}
