import Foundation

nonisolated struct RevenueRange: Codable, Hashable, Sendable, Identifiable {
    var days: Int
    var label: String
    var caption: String
    var total: String
    var count: String
    var split: String

    var id: Int { days }
}
