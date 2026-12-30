import Foundation

nonisolated struct TeamMember: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var email: String
    var role: String
    var me: Bool
}
