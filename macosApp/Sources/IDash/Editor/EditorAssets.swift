import CoreGraphics
import CoreText

nonisolated struct EditorAssets: @unchecked Sendable {
    static let placeholder = "/photo-placeholder.webp"
    var images: [String: CGImage] = [:]
    var fonts: [String: CTFontDescriptor] = [:]
    nonisolated(unsafe) static let fallback = FontLibrary.system("", 700)

    func font(_ layer: Layer, size: CGFloat) -> CTFont {
        let descriptor = fonts[layer.fontKey] ?? Self.fallback
        return CTFontCreateWithFontDescriptor(descriptor, size, nil)
    }
}
