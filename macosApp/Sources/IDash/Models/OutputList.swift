import Foundation

nonisolated struct OutputList: Codable, Hashable, Sendable {
    var total: String
    var active: String
    var size: String
    var devices: [Option]
    var items: [PhotoOutput]
}
