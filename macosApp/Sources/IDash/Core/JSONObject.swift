import Foundation

typealias JSONObject = [String: JSONValue]

nonisolated extension Dictionary where Key == String, Value == JSONValue {
    func str(_ key: String, _ fallback: String = "") -> String {
        guard let v = self[key], !v.isNull else { return fallback }
        return v.string
    }
    func num(_ key: String, _ fallback: Double = 0) -> Double { self[key]?.number ?? fallback }
    func int(_ key: String, _ fallback: Int = 0) -> Int {
        guard let v = self[key]?.number, abs(v) < 1e12 else { return fallback }
        return Int(v)
    }
    func bool(_ key: String, _ fallback: Bool = false) -> Bool { self[key]?.bool ?? fallback }
    func obj(_ key: String) -> JSONObject { self[key]?.object ?? [:] }
    func objs(_ key: String) -> [JSONObject] {
        if case .array(let list)? = self[key] { list.compactMap(\.object) } else { [] }
    }
    func has(_ key: String) -> Bool { !(self[key]?.isNull ?? true) }

    var encoded: String {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.withoutEscapingSlashes, .sortedKeys]
        return (try? encoder.encode(self)).map { String(decoding: $0, as: UTF8.self) } ?? "{}"
    }

    subscript(text key: String) -> String {
        get { str(key) }
        set { self[key] = .string(newValue) }
    }
    subscript(flag key: String) -> Bool {
        get { bool(key) }
        set { self[key] = .bool(newValue) }
    }
    subscript(number key: String) -> Double {
        get { num(key) }
        set { self[key] = .number(newValue) }
    }
    subscript(integer key: String) -> Int {
        get { int(key) }
        set { self[key] = .number(Double(newValue)) }
    }
}
