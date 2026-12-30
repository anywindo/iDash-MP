import Foundation

nonisolated struct Overview: Codable, Hashable, Sendable {
    var stats: [Stat]
    var ranges: [RevenueRange]
    var series: [RevenueDay]
    var alerts: [OverviewAlert]
    var recent: [Payment]
    var devices: [Device]
    var perDevice: [DeviceRevenue]
    var vouchers: [Voucher]
    var voucherFooter: String
    var commands: [CommandItem]
}
