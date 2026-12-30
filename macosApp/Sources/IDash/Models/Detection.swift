import Foundation

nonisolated struct Detection: Codable, Hashable, Sendable {
    var status: String
    var notice: String
    var slots: [[Double]]
}
