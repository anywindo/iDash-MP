import Foundation

nonisolated struct RemoteCommandSpec: Codable, Hashable, Sendable, Identifiable {
    var type: String
    var title: String
    var desc: String

    var id: String { type }
}
