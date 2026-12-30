import AppKit
import CoreText

/// Downloads and caches the Google Fonts the web editor offers.
actor FontLibrary {
    static let shared = FontLibrary()
    private var faces: [String: URL] = [:]

    /// Returns a cached TrueType file, downloading it when needed.
    func file(_ family: String, _ weight: Int) async -> URL? {
        let key = "\(family)-\(weight)"
        if let hit = faces[key] { return hit }
        let dir = URL.cachesDirectory.appending(path: "space.arwndoprtma.ibooth.dash/fonts")
        let file = dir.appending(path: key.replacing(" ", with: "_") + ".ttf")
        if FileManager.default.fileExists(atPath: file.path()), Self.graphicsFont(file) != nil { faces[key] = file; return file }
        let base = "https://fonts.googleapis.com/css2?family=" + family.replacing(" ", with: "+")
        // Google Fonts serves TrueType to clients without a browser user agent.
        let agent = "iBoothDash/1.0"
        do {
            var css = try? await ImageStore.download("\(base):wght@\(weight)", agent: agent)
            if css == nil { css = try await ImageStore.download(base, agent: agent) }
            let text = String(decoding: css ?? Data(), as: UTF8.self)
            guard let match = text.firstMatch(of: /url\((https:\/\/[^)]+)\)/) else { return nil }
            let data = try await ImageStore.download(String(match.1), agent: agent)
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            guard Self.graphicsFont(file) != nil else { try? FileManager.default.removeItem(at: file); return nil }
            faces[key] = file
            return file
        } catch { return nil }
    }

    nonisolated static func graphicsFont(_ url: URL) -> CGFont? {
        CGDataProvider(url: url as CFURL).flatMap(CGFont.init)
    }

    nonisolated static func system(_ family: String, _ weight: Int) -> CTFontDescriptor {
        let candidates: [String] = switch family {
        case "Georgia", "Playfair Display": ["Georgia", "Times New Roman"]
        case "Courier New", "Space Mono": ["Courier New", "Menlo"]
        case "Impact", "Bebas Neue": ["Impact", "Arial Narrow"]
        case "Pacifico": ["Snell Roundhand", "Comic Sans MS"]
        default: [family, "Helvetica Neue", "Arial"]
        }
        let traits: [(Int, CGFloat)] = [(100, -0.8), (200, -0.6), (300, -0.4), (400, 0), (500, 0.23), (600, 0.3), (700, 0.4), (800, 0.56), (900, 0.62)]
        let trait = traits.min { abs($0.0 - weight) < abs($1.0 - weight) }!.1
        for name in candidates where !name.isEmpty {
            let descriptor = CTFontDescriptorCreateWithAttributes([
                kCTFontFamilyNameAttribute: name, kCTFontTraitsAttribute: [kCTFontWeightTrait: trait],
            ] as CFDictionary)
            if let found = CTFontDescriptorCreateMatchingFontDescriptor(descriptor, Set([kCTFontFamilyNameAttribute]) as CFSet) { return found }
        }
        return NSFont.systemFont(ofSize: 12, weight: NSFont.Weight(trait)).fontDescriptor as CTFontDescriptor
    }
}
