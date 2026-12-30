import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

nonisolated enum Bitmap {
    static let space = CGColorSpace(name: CGColorSpace.sRGB)!

    static func context(_ width: Int, _ height: Int) -> CGContext? {
        let ctx = CGContext(data: nil, width: max(1, width), height: max(1, height), bitsPerComponent: 8, bytesPerRow: max(1, width) * 4,
                            space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
        ctx?.interpolationQuality = .high
        return ctx
    }

    static func decode(_ data: Data, maxDim: Int = 4096) -> CGImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let info = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any]
        let longest = max(info?[kCGImagePropertyPixelWidth] as? Int ?? maxDim, info?[kCGImagePropertyPixelHeight] as? Int ?? 0)
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: min(longest, maxDim),
        ]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    }

    static func decode(dataURL: String) -> Data? {
        guard let comma = dataURL.firstIndex(of: ",") else { return nil }
        var body = dataURL[dataURL.index(after: comma)...].filter { !$0.isWhitespace }
            .replacing("-", with: "+").replacing("_", with: "/")
        if body.count % 4 != 0 { body += String(repeating: "=", count: 4 - body.count % 4) }
        return Data(base64Encoded: body)
    }

    static func resize(_ image: CGImage, _ width: Int, _ height: Int, background: CGColor? = nil) -> CGImage? {
        guard let ctx = context(width, height) else { return nil }
        let rect = CGRect(x: 0, y: 0, width: width, height: height)
        if let background { ctx.setFillColor(background); ctx.fill(rect) }
        ctx.draw(image, in: rect)
        return ctx.makeImage()
    }

    static func encode(_ image: CGImage, type: UTType = .png, quality: Double = 1) -> Data {
        let data = NSMutableData()
        guard let dest = CGImageDestinationCreateWithData(data, type.identifier as CFString, 1, nil) else { return Data() }
        CGImageDestinationAddImage(dest, image, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
        CGImageDestinationFinalize(dest)
        return data as Data
    }

    static func dataURL(_ mime: String, _ data: Data) -> String { "data:\(mime);base64,\(data.base64EncodedString())" }

    static func rgba(_ image: CGImage, _ width: Int, _ height: Int) -> Data {
        guard let ctx = context(width, height), let bytes = ctx.data else { return Data() }
        ctx.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
        return Data(bytes: bytes, count: width * height * 4)
    }

    static func isOpaque(_ image: CGImage) -> Bool {
        if [.none, .noneSkipFirst, .noneSkipLast].contains(image.alphaInfo) { return true }
        let data = rgba(image, min(image.width, 512), min(image.height, 512))
        return stride(from: 3, to: data.count, by: 4).allSatisfy { data[$0] == 255 }
    }

    /// macOS has no WebP encoder, so opaque images use JPEG when PNG is too large, and others are downscaled.
    static func compressed(_ source: CGImage, maxBytes: Int) -> (String, CGImage) {
        var image = source
        var png = encode(image)
        if png.count <= maxBytes { return (dataURL("image/png", png), image) }
        let jpeg = isOpaque(image)
        var quality = 0.9
        for attempt in 0..<14 {
            if jpeg {
                let data = encode(image, type: .jpeg, quality: quality)
                if data.count <= maxBytes || attempt == 13 { return (dataURL("image/jpeg", data), image) }
                if quality > 0.55 { quality -= 0.15; continue }
            }
            guard let smaller = resize(image, max(1, image.width * 4 / 5), max(1, image.height * 4 / 5)) else { break }
            image = smaller
            if !jpeg {
                png = encode(image)
                if png.count <= maxBytes { break }
            }
        }
        return (dataURL("image/png", png), image)
    }

    static func branding(_ data: Data, background: Bool) throws -> String {
        guard let image = decode(data, maxDim: background ? 1280 : 400) else { throw CoreError("Unsupported image") }
        if !background { return dataURL("image/png", encode(image)) }
        guard let flat = resize(image, image.width, image.height, background: CGColor(gray: 0, alpha: 1)) else { throw CoreError("Unsupported image") }
        return dataURL("image/jpeg", encode(flat, type: .jpeg, quality: 0.78))
    }
}
