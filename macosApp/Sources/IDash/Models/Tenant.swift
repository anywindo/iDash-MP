import Foundation

nonisolated struct Tenant: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var name: String
    var price: Int
    var reprintPrice: Int?
    var expiry: Int
    var alerts: Bool
    var webhook: String
    var chatId: String
    var threshold: Int
}
