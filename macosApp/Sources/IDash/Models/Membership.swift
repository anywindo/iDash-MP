import Foundation

nonisolated struct Membership: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var name: String
    var role: String
}
