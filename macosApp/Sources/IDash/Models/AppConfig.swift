import Foundation

nonisolated struct AppConfig: Codable, Hashable, Sendable {
    var configured: Bool
    var siteKey: String
    var webUrl: String
    var language: String
    var strings: [String:String]
    var theme: String
    var sound: Bool
    var email: String
    var legalVersion: String
    var legalDocs: [String]
    var defaultExport: JSONObject
    var remoteCommands: [RemoteCommandSpec]
    var kioskGroups: [KioskGroupSpec]
    var kioskDefaults: [String:JSONObject]
    var presets: [PresetSpec]
    var themes: [String]
    var colorStyles: [String]
    var fonts: [String]
    var googleFonts: [String]
    var blendModes: [String]
    var layouts: [[Int]]
}
