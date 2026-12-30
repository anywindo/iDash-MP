import Foundation

nonisolated struct TemplateList: Codable, Hashable, Sendable {
    var local: [TemplateSummary]
    var cloud: [TemplateSummary]
    var devices: [Device]
}
