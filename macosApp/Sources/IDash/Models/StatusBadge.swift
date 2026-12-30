import Foundation

nonisolated struct StatusBadge: Codable, Hashable, Sendable {
    var text: String
    var tone: Tone
}
