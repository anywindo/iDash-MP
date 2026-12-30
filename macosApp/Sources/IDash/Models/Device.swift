import Foundation

nonisolated struct Device: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var deviceId: String
    var name: String
    var online: Bool
    var lastSeen: String
    var badges: [StatusBadge]
    var camera: StatusBadge
    var printer: StatusBadge
    var paperRemaining: Int?
    var paperCapacity: Int
    var printCount: Int
    var lowPaper: Bool
    var maintenance: Bool
    var maintenanceMessage: String
    var freeEvent: Bool
    var kioskActive: Bool
    var price: Int?
    var reprintPrice: Int?
    var hours: Bool
    var open: String
    var close: String
    var summary: String
    var meta: String
    var platform: String
    var disk: String
    var logUptime: String
    var cameraLabel: String
    var printerName: String
    var printerLabel: String
    var exportSummary: String
    var hardware: JSONObject
    var templateCounts: String
    var settings: JSONObject?
    var reported: Bool?
}
