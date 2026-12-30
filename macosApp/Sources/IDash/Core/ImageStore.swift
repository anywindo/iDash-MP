import CoreGraphics
import Foundation

/// Loads http, data URL, and bundled dashboard images.
actor ImageStore {
    static let shared = ImageStore()
    private var cache: [String: (String, CGImage)] = [:]
    private var order: [String] = []
    private var cost = 0
    private let limit = 200 * 1024 * 1024
    private var running: [String: Task<CGImage, any Error>] = [:]

    nonisolated static func download(_ url: String, agent: String? = nil) async throws -> Data {
        guard let target = URL(string: url) else { throw CoreError("Invalid URL") }
        var request = URLRequest(url: target, timeoutInterval: 60)
        if let agent { request.setValue(agent, forHTTPHeaderField: "User-Agent") }
        let (data, response) = try await URLSession.shared.data(for: request)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else { throw CoreError("HTTP \(status)") }
        return data
    }

    func image(_ src: String, maxDim: Int = 4096) async throws -> CGImage {
        let key = "\(maxDim)|\(src.count)|\(src.hashValue)"
        if let hit = cache[key], hit.0 == src { return hit.1 }
        if let task = running[key] { return try await task.value }
        let task = Task.detached { () throws -> CGImage in
            let data: Data?
            if src.hasPrefix("data:") { data = Bitmap.decode(dataURL: src) }
            else if src.hasPrefix("http://") || src.hasPrefix("https://") { data = try await Self.download(src) }
            else if src.hasPrefix("/") && !src.contains("..") { data = Assets.data("media" + src) }
            else { data = nil }
            guard let data, let image = Bitmap.decode(data, maxDim: maxDim) else { throw CoreError("Unsupported image") }
            return image
        }
        running[key] = task
        defer { running[key] = nil }
        let image = try await task.value
        cache[key] = (src, image)
        order.append(key)
        cost += image.bytesPerRow * image.height
        while cost > limit, order.count > 1 {
            if let old = cache.removeValue(forKey: order.removeFirst()) { cost -= old.1.bytesPerRow * old.1.height }
        }
        return image
    }
}
