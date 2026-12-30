import Foundation

nonisolated struct PhotoOutput: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var deviceId: String
    var name: String
    var sessionId: String
    var device: String
    var active: Bool
    var media: String
    var size: String
    var created: String
    var badge: StatusBadge
    var preview: String
    var shareUrl: String
    var photos: [String]
    var links: [MediaLink]
}
