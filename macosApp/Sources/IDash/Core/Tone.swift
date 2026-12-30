import Foundation

nonisolated enum Tone: String, Codable, Hashable, Sendable {
    case neutral, ok, warn, err, accent
}
