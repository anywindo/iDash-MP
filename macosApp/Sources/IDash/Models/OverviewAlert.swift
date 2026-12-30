import Foundation

nonisolated struct OverviewAlert: Codable, Hashable, Sendable, Identifiable {
    var title: String
    var detail: String
    var tone: Tone
    var payment: Bool

    var id: String { title }
}
