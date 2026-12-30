import Foundation

nonisolated struct DeviceDetail: Codable, Hashable, Sendable {
    var device: Device
    var commands: [CommandItem]
}
