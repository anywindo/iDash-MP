import Foundation

nonisolated struct Voucher: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var code: String
    var active: Bool
    var discount: String
    var usage: String
    var details: String
}
