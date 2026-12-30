import Foundation

nonisolated struct Stat: Codable, Hashable, Sendable, Identifiable {
    var label: String
    var value: String
    var hint: String

    var id: String { label }
}
