import Foundation

nonisolated struct ExportFile: Codable, Hashable, Sendable {
    var name: String
    var csv: String
}
