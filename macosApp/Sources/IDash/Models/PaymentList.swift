import Foundation

nonisolated struct PaymentList: Codable, Hashable, Sendable {
    var items: [Payment]
    var devices: [Option]
    var total: Int
    var statuses: [Option]
}
