import Foundation

nonisolated struct KioskOptionSpec: Codable, Hashable, Sendable, Identifiable {
    var key: String
    var label: String

    var id: String { key }
}
