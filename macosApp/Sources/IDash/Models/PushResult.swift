import Foundation

nonisolated struct PushResult: Codable, Hashable, Sendable {
    var message: String
    var payload: JSONObject
}
