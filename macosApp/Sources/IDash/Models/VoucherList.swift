import Foundation

nonisolated struct VoucherList: Codable, Hashable, Sendable {
    var vouchers: [Voucher]
    var devices: [Option]
}
