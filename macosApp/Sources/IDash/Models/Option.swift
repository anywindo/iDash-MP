import Foundation

nonisolated struct Option: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var label: String
}
