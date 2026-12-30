import Foundation

nonisolated struct LogList: Codable, Hashable, Sendable {
    var devices: [Device]
    var commands: [CommandItem]
    var types: [Option]
    var logs: [UsageLog]
}
