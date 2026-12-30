import Foundation
import IDashCore

final class MemoryStore: NSObject, KeyValueStore {
    private var values: [String: Any] = [:]
    private var secret: String?
    func getString(key: String) -> String? { values[key] as? String }
    func putString(key: String, value: String?) { values[key] = value }
    func getBoolean(key: String, default fallback: Bool) -> Bool { values[key] as? Bool ?? fallback }
    func putBoolean(key: String, value: Bool) { values[key] = value }
    func readSecret() -> String? { secret }
    func writeSecret(value: String?) { secret = value }
}
