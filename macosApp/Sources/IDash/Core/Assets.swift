import Foundation

/// Files shared with the other platforms, copied from shared/assets at build time.
nonisolated enum Assets {
    static let root: URL = {
        if let bundled = Bundle.main.resourceURL?.appending(path: "assets"), FileManager.default.fileExists(atPath: bundled.path()) {
            return bundled
        }
        // Running unbundled (swift run / swift test) from a source checkout.
        var url = URL(filePath: #filePath)
        for _ in 0..<5 { url.deleteLastPathComponent() }
        return url.appending(path: "shared/assets")
    }()

    static func url(_ path: String) -> URL { root.appending(path: path) }
    static func data(_ path: String) -> Data? { try? Data(contentsOf: url(path)) }
    static func text(_ path: String) -> String { (try? String(contentsOf: url(path), encoding: .utf8)) ?? "{}" }
}
