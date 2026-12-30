import Foundation

nonisolated struct PresetSpec: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var label: String
    var mm: String
}
