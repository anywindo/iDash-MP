import Foundation
import Observation

@Observable
final class Localizer {
    static let shared = Localizer()
    var language = "id"
    var strings: [String: String] = [:]
    var locale: Locale { Locale(identifier: language == "en" ? "en_US" : "id_ID") }

    func text(_ key: String, _ vars: [String: any CustomStringConvertible] = [:]) -> String {
        var result = strings[key] ?? key
        for (name, value) in vars { result = result.replacing("{{\(name)}}", with: value.description) }
        return result
    }
}

/// Looks up dashboard copy from the shared translation files.
func tr(_ key: String, _ vars: [String: any CustomStringConvertible] = [:]) -> String {
    Localizer.shared.text(key, vars)
}
