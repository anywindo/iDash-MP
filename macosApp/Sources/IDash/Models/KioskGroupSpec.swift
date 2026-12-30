import Foundation

nonisolated struct KioskGroupSpec: Codable, Hashable, Sendable, Identifiable {
    var title: String
    var options: [KioskOptionSpec]

    var id: String { title }
}
