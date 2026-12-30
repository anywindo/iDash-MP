import Foundation

nonisolated struct MediaLink: Codable, Hashable, Sendable, Identifiable {
    var label: String
    var url: String

    var id: String { label + url }
}
