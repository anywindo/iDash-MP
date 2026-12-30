import Foundation
import IDashCore
import Security

/// Preferences in UserDefaults and the auth session in the login keychain.
nonisolated final class MacStore: NSObject, KeyValueStore, @unchecked Sendable {
    private let defaults: UserDefaults
    /// IDASH_DATA_DIR isolates test runs from the real profile and keychain.
    private let isolated = ProcessInfo.processInfo.environment["IDASH_DATA_DIR"].map { URL(filePath: $0) }

    override init() {
        defaults = isolated == nil ? .standard : UserDefaults(suiteName: "space.arwndoprtma.ibooth.dash.isolated")!
        if let isolated { try? FileManager.default.createDirectory(at: isolated, withIntermediateDirectories: true) }
    }

    func getString(key: String) -> String? { defaults.string(forKey: key) }

    func putString(key: String, value: String?) { defaults.set(value, forKey: key) }

    func getBoolean(key: String, default fallback: Bool) -> Bool { defaults.object(forKey: key) as? Bool ?? fallback }

    func putBoolean(key: String, value: Bool) { defaults.set(value, forKey: key) }

    private var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: "space.arwndoprtma.ibooth.dash",
         kSecAttrAccount as String: "session"]
    }

    func readSecret() -> String? {
        if let isolated { return try? String(contentsOf: isolated.appending(path: "session"), encoding: .utf8) }
        var request = query
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        guard SecItemCopyMatching(request as CFDictionary, &item) == errSecSuccess, let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func writeSecret(value: String?) {
        if let isolated {
            let file = isolated.appending(path: "session")
            if let value { try? value.write(to: file, atomically: true, encoding: .utf8) } else { try? FileManager.default.removeItem(at: file) }
            return
        }
        guard let value else {
            SecItemDelete(query as CFDictionary)
            return
        }
        let data = Data(value.utf8)
        if SecItemUpdate(query as CFDictionary, [kSecValueData as String: data] as CFDictionary) == errSecItemNotFound {
            var item = query
            item[kSecValueData as String] = data
            SecItemAdd(item as CFDictionary, nil)
        }
    }
}
