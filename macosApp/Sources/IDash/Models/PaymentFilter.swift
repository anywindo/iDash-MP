import Foundation

nonisolated struct PaymentFilter: Codable, Hashable, Sendable {
    var ids: [String]
    var summary: String
}
