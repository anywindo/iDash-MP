import CoreGraphics
import Foundation
import IDashCore
import SwiftUI

nonisolated struct RGBA: Hashable, Sendable {
    var r, g, b, a: Double

    static let black = RGBA(argb: 0xFF00_0000)
    static let white = RGBA(argb: 0xFFFF_FFFF)

    init(r: Double, g: Double, b: Double, a: Double = 1) { (self.r, self.g, self.b, self.a) = (r, g, b, a) }

    init(argb v: UInt32) {
        func ch(_ s: UInt32) -> Double { Double((v >> s) & 0xFF) / 255 }
        self.init(r: ch(16), g: ch(8), b: ch(0), a: ch(24))
    }

    var argb: UInt32 {
        func ch(_ v: Double) -> UInt32 { UInt32((min(1, max(0, v)) * 255).rounded()) }
        return ch(a) << 24 | ch(r) << 16 | ch(g) << 8 | ch(b)
    }

    var hex: String { String(format: "#%06x", argb & 0xFF_FFFF) }
    var cg: CGColor { CGColor(srgbRed: r, green: g, blue: b, alpha: a) }
    var color: Color { Color(.sRGB, red: r, green: g, blue: b, opacity: a) }

    static func parse(_ css: String, fallback: RGBA = .black) -> RGBA {
        if css.hasPrefix("#"), css.utf8.count == 7, let v = UInt32(css.dropFirst(), radix: 16) { return RGBA(argb: 0xFF00_0000 | v) }
        if css.isEmpty { return fallback }
        return RGBA(argb: UInt32(bitPattern: CoreBridgeKt.cssColor(css: css, fallback: Int32(bitPattern: fallback.argb))))
    }
}
