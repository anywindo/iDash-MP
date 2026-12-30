import Foundation

nonisolated struct PaymentConfig: Codable, Hashable, Sendable {
    var environment: String
    var merchantId: String
    var serverKeyHint: String?
    var isEnabled: Bool
}
