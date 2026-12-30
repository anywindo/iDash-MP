import Foundation

nonisolated struct DeviceRevenue: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var name: String
    var total: String
    var share: Double
    var count: String
}
