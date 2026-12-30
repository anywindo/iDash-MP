import Foundation

nonisolated struct Payment: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var orderId: String
    var status: String
    var state: String
    var amountValue: Int
    var createdValue: Int
    var amount: String
    var badge: StatusBadge
    var device: String
    var type: String
    var typeDetail: String
    var time: String
    var providerId: String
    var created: String
    var paid: String
    var expires: String

    var stateLabel: String { badge.text }
}
