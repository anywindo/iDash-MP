import Foundation

nonisolated struct Account: Codable, Hashable, Sendable {
    var userId: String
    var email: String
    var isOwner: Bool
    var tenant: Tenant
    var memberships: [Membership]
}
