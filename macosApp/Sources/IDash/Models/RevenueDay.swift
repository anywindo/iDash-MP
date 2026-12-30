import Foundation

nonisolated struct RevenueDay: Codable, Hashable, Sendable, Identifiable {
    var id: String
    var time: Int
    var session: Int
    var reprint: Int
    var title: String

    var date: Date { Date(timeIntervalSince1970: Double(time) / 1000) }
}
