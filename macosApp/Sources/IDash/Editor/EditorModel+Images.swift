import CoreGraphics
import Foundation
import IDashCore

extension EditorModel {
    /// Imports an image and returns its handle and pixel size.
    func importImage(_ url: URL, maxDim: Int = 4096, maxBytes: Int = 2 * 1024 * 1024) async throws -> (src: String, width: Int, height: Int) {
        let (data, image) = try await Self.encode(url, maxDim, maxBytes)
        let src = bridge.intern(src: data)
        store(image, for: src)
        return (src, image.width, image.height)
    }

    @concurrent private nonisolated static func encode(_ url: URL, _ maxDim: Int, _ maxBytes: Int) async throws -> (String, CGImage) {
        guard let image = Bitmap.decode(try Data(contentsOf: url), maxDim: maxDim) else { throw CoreError("Unsupported image") }
        return Bitmap.compressed(image, maxBytes: maxBytes)
    }

    @concurrent private nonisolated static func pixels(_ image: CGImage, _ w: Int, _ h: Int) async -> Data { Bitmap.rgba(image, w, h) }

    func detect(_ frame: String, _ w: Int, _ h: Int) async throws -> Detection {
        var data: Data?
        if !frame.isEmpty {
            var image = assets.images[frame]
            if image == nil { image = try await ImageStore.shared.image(resolve(frame)) }
            data = await Self.pixels(image!, w, h)
        }
        let raw: String = await withCheckedContinuation { c in
            let done: @Sendable (String) -> Void = { c.resume(returning: $0) }
            if let data { bridge.detectSlots(rgba: data, width: Int32(w), height: Int32(h), done: done) }
            else { bridge.detectNone(width: Int32(w), height: Int32(h), done: done) }
        }
        return try JSONDecoder().decode(Detection.self, from: Data(raw.utf8))
    }

    func frameSize(_ w: Int, _ h: Int) -> (Int, Int) {
        let s = bridge.framePreset(width: Int32(w), height: Int32(h))
        return (s[0].intValue, s[1].intValue)
    }

    func wizardSize(_ w: Int, _ h: Int) -> (Int, Int) {
        let s = bridge.wizardSize(width: Int32(w), height: Int32(h))
        return (s[0].intValue, s[1].intValue)
    }

    func pickFrame() {
        Task {
            guard let url = await Desktop.pickImage() else { return }
            task("editor.toast.frameProcessFailed") { [self] in
                app.notify(tr("editor.toast.compressingFrame"))
                let f = try await importImage(url)
                let (w, h) = frameSize(f.width, f.height)
                let found = try await detect(f.src, w, h)
                perform("applySlots", ["frame": .string(f.src), "width": JSONValue(f.width), "height": JSONValue(f.height)])
                app.notify(found.notice)
            }
        }
    }

    func matchSlots() {
        task("editor.toast.frameProcessFailed") { [self] in
            app.notify(tr("editor.toast.analyzingSlots"))
            let found = try await detect(doc.frame, doc.width, doc.height)
            perform("applySlots")
            app.notify(found.notice)
        }
    }

    func pickImage(replacing id: String? = nil) {
        Task { if let url = await Desktop.pickImage() { placeImage(url, replacing: id) } }
    }

    func placeImage(_ url: URL, replacing id: String? = nil) {
        task("editor.toast.imageLoadFailed") { [self] in
            // Image layers are stored inline, so keep them well under the 1.5 MB layer budget.
            let f = try await importImage(url, maxDim: 1600, maxBytes: 400 * 1024)
            perform("image", ["src": .string(f.src), "width": JSONValue(f.width), "height": JSONValue(f.height), "id": JSONValue(id)])
        }
    }
}
