import CoreGraphics
import CoreText
import Foundation

/// Core Graphics port of the dashboard's layer compositor.
nonisolated struct Renderer {
    let assets: EditorAssets

    func render(_ t: EditorSnapshot, scale: CGFloat = 1, frameOpacity: CGFloat = 1, preview: Bool = true, bake: Bool = false) -> CGImage? {
        let w = max(1, Int(CGFloat(t.width) * scale)), h = max(1, Int(CGFloat(t.height) * scale))
        guard let ctx = Bitmap.context(w, h) else { return nil }
        let k = CGFloat(w) / CGFloat(t.width)
        ctx.translateBy(x: 0, y: CGFloat(h))
        ctx.scaleBy(x: k, y: -CGFloat(h) / CGFloat(t.height))
        let bounds = CGRect(x: 0, y: 0, width: t.width, height: t.height)
        ctx.setFillColor(RGBA.parse(t.background, fallback: .white).cg)
        ctx.fill(bounds)
        let frame = assets.images[t.frame]
        if bake, let frame { ctx.drawUpright(frame, in: bounds) }

        var slot = 0
        walk(ctx, t.layers, k: k, bake: bake, photo: preview ? assets.images[EditorAssets.placeholder] : nil, slot: &slot)

        if bake {
            ctx.setBlendMode(.clear)
            punch(ctx, t.layers)
        } else if let frame {
            ctx.setAlpha(frameOpacity)
            ctx.drawUpright(frame, in: bounds)
        }
        return ctx.makeImage()
    }

    private func walk(_ ctx: CGContext, _ layers: [Layer], k: CGFloat, bake: Bool, photo: CGImage?, slot: inout Int) {
        for l in layers where l.visible {
            ctx.saveGState()
            defer { ctx.restoreGState() }
            ctx.translateBy(x: l.x + l.w / 2, y: l.y + l.h / 2)
            ctx.rotate(by: l.rotation * .pi / 180)
            ctx.scaleBy(x: l.bool("flipX") ? -1 : 1, y: l.bool("flipY") ? -1 : 1)
            ctx.translateBy(x: -l.w / 2, y: -l.h / 2)
            if l.type == "slot" {
                if !bake { drawSlot(ctx, l, slot, photo) }
                slot += 1
                continue
            }
            let alpha = min(1, max(0, l.opacity))
            let blend = Self.blend(l.str("blendMode"))
            let layered = alpha < 1 || blend != .normal
            if layered {
                ctx.setAlpha(alpha)
                ctx.setBlendMode(blend)
                ctx.beginTransparencyLayer(auxiliaryInfo: nil)
            }
            if l.bool("shadowEnabled") {
                // Canvas shadows ignore transforms; Core Graphics shadows use bottom-up device space.
                let dy = l.num("shadowOffsetY") == 0 ? 6 : l.num("shadowOffsetY")
                ctx.setShadow(offset: CGSize(width: l.num("shadowOffsetX") * k, height: -dy * k), blur: l.positive("shadowBlur", 12) * k,
                              color: color(l.str("shadowColor"), "rgba(0,0,0,0.35)"))
            }
            if l.type == "group" { walk(ctx, l.children, k: k, bake: bake, photo: photo, slot: &slot) } else { drawContent(ctx, l) }
            if layered { ctx.endTransparencyLayer() }
        }
    }

    private func punch(_ ctx: CGContext, _ layers: [Layer]) {
        for l in layers where l.visible {
            if l.type == "group" {
                ctx.scoped { ctx.translateBy(x: l.x, y: l.y); punch(ctx, l.children) }
            } else if l.type == "slot" {
                ctx.scoped {
                    ctx.translateBy(x: l.x + l.w / 2, y: l.y + l.h / 2)
                    ctx.rotate(by: l.rotation * .pi / 180)
                    ctx.translateBy(x: -l.w / 2, y: -l.h / 2)
                    ctx.addPath(Self.rounded(l.w, l.h, l.num("radius")))
                    ctx.fillPath()
                }
            }
        }
    }

    static func blend(_ mode: String) -> CGBlendMode {
        switch mode {
        case "multiply": .multiply
        case "screen": .screen
        case "overlay": .overlay
        case "darken": .darken
        case "lighten": .lighten
        default: .normal
        }
    }

    static func rounded(_ w: CGFloat, _ h: CGFloat, _ radius: CGFloat) -> CGPath {
        let rect = CGRect(x: 0, y: 0, width: max(0, w), height: max(0, h))
        let r = min(max(0, radius), rect.width / 2, rect.height / 2)
        return r <= 0 ? CGPath(rect: rect, transform: nil) : CGPath(roundedRect: rect, cornerWidth: r, cornerHeight: r, transform: nil)
    }

    private func color(_ raw: String, _ fallback: String) -> CGColor { RGBA.parse(raw.isEmpty ? fallback : raw).cg }

    private func fitted(_ image: CGImage, _ w: CGFloat, _ h: CGFloat, cover: Bool) -> CGRect {
        let iw = CGFloat(image.width), ih = CGFloat(image.height)
        let s = cover ? max(w / iw, h / ih) : min(w / iw, h / ih)
        return CGRect(x: (w - iw * s) / 2, y: (h - ih * s) / 2, width: iw * s, height: ih * s)
    }

    private func drawSlot(_ ctx: CGContext, _ l: Layer, _ index: Int, _ photo: CGImage?) {
        let w = l.w, h = l.h
        let path = Self.rounded(w, h, l.num("radius"))
        ctx.scoped {
            ctx.addPath(path); ctx.clip()
            ctx.setFillColor(RGBA(argb: 0xFFE2_E8F0).cg)
            ctx.fill(CGRect(x: 0, y: 0, width: w, height: h))
            if let photo { ctx.drawUpright(photo, in: fitted(photo, w, h, cover: l.str("fit", "cover") == "cover")) }
        }
        ctx.setStrokeColor(RGBA(argb: 0xFF63_66F1).cg)
        ctx.setLineWidth(max(2, min(w, h) / 120))
        ctx.addPath(path); ctx.strokePath()
        let size = min(64, max(18, min(w, h) / 6))
        ctx.setFillColor(RGBA(argb: 0xCC11_1827).cg)
        ctx.fillEllipse(in: CGRect(x: size * 0.3, y: size * 0.3, width: size * 1.4, height: size * 1.4))
        let font = CTFontCreateWithFontDescriptor(EditorAssets.fallback, size * 0.8, nil)
        let line = Self.line("\(index + 1)", font, 0)
        let width = CTLineGetTypographicBounds(line, nil, nil, nil)
        ctx.setFillColor(RGBA.white.cg)
        draw(ctx, line, x: size - width / 2, baseline: size + CTFontGetCapHeight(font) / 2)
    }

    private static func line(_ text: String, _ font: CTFont, _ spacing: CGFloat) -> CTLine {
        var attributes: [NSAttributedString.Key: Any] = [
            NSAttributedString.Key(kCTFontAttributeName as String): font,
            NSAttributedString.Key(kCTForegroundColorFromContextAttributeName as String): true,
        ]
        if spacing != 0 { attributes[NSAttributedString.Key(kCTKernAttributeName as String)] = spacing }
        return CTLineCreateWithAttributedString(NSAttributedString(string: text, attributes: attributes))
    }

    private func draw(_ ctx: CGContext, _ line: CTLine, x: CGFloat, baseline: CGFloat) {
        ctx.scoped {
            ctx.translateBy(x: x, y: baseline)
            ctx.scaleBy(x: 1, y: -1)
            ctx.textMatrix = .identity
            ctx.textPosition = .zero
            CTLineDraw(line, ctx)
        }
    }

    private func drawContent(_ ctx: CGContext, _ l: Layer) {
        let w = l.w, h = l.h
        let stroke = l.str("stroke"), strokeWidth = l.num("strokeWidth")
        switch l.type {
        case "rect", "ellipse", "star", "polygon":
            let shape = Self.shape(l)
            if l.str("fillType") == "gradient" {
                let a = l.num("gradientAngle", 45) * .pi / 180
                let len = (abs(w * cos(a)) + abs(h * sin(a))) / 2
                let colors = [color(l.str("gradientColor1"), "#6366f1"), color(l.str("gradientColor2"), "#ec4899")] as CFArray
                if let gradient = CGGradient(colorsSpace: Bitmap.space, colors: colors, locations: [0, 1]) {
                    // Clip inside a layer so the group shadow applies to the gradient as a whole.
                    ctx.beginTransparencyLayer(auxiliaryInfo: nil)
                    ctx.scoped {
                        ctx.addPath(shape); ctx.clip()
                        ctx.drawLinearGradient(gradient, start: CGPoint(x: w / 2 - cos(a) * len, y: h / 2 - sin(a) * len),
                                               end: CGPoint(x: w / 2 + cos(a) * len, y: h / 2 + sin(a) * len),
                                               options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
                    }
                    ctx.endTransparencyLayer()
                }
            } else if !l.str("fill").isEmpty {
                ctx.setFillColor(RGBA.parse(l.str("fill")).cg)
                ctx.addPath(shape); ctx.fillPath()
            }
            if !stroke.isEmpty && strokeWidth > 0 {
                ctx.setStrokeColor(RGBA.parse(stroke).cg); ctx.setLineWidth(strokeWidth)
                ctx.addPath(shape); ctx.strokePath()
            }
        case "line":
            ctx.setFillColor(color(stroke, "#111827"))
            ctx.fill(CGRect(x: 0, y: 0, width: w, height: max(1, strokeWidth != 0 ? strokeWidth : h != 0 ? h : 4)))
        case "arrow":
            let ink = color(stroke, "#111827")
            let sw = max(2, strokeWidth != 0 ? strokeWidth : 6), pl = l.positive("pointerLength", 18), pw = l.positive("pointerWidth", 18)
            let end = max(0, w - pl)
            ctx.setStrokeColor(ink); ctx.setFillColor(ink); ctx.setLineWidth(sw)
            if end > 0 { ctx.strokeLineSegments(between: [CGPoint(x: 0, y: h / 2), CGPoint(x: end, y: h / 2)]) }
            ctx.addLines(between: [CGPoint(x: w, y: h / 2), CGPoint(x: end, y: h / 2 - pw / 2), CGPoint(x: end, y: h / 2 + pw / 2)])
            ctx.closePath(); ctx.fillPath()
        case "text":
            let size = l.positive("fontSize", 44), align = l.str("align").orNil ?? "center"
            let font = assets.font(l, size: size)
            let ascent = CTFontGetAscent(font)
            let x = align == "center" ? w / 2 : align == "right" ? w : 0
            let lineHeight = size * l.positive("lineHeight", 1.2)
            ctx.setFillColor(color(l.str("color"), "#111827"))
            ctx.setStrokeColor(RGBA.parse(stroke).cg)
            for (i, text) in l.str("text").components(separatedBy: "\n").enumerated() where !text.isEmpty {
                let line = Self.line(text, font, l.num("letterSpacing"))
                let width = CTLineGetTypographicBounds(line, nil, nil, nil)
                ctx.scoped {
                    ctx.translateBy(x: x, y: Double(i) * lineHeight + ascent)
                    if width > w && w > 0 { ctx.scaleBy(x: w / width, y: 1) }
                    let offset = align == "center" ? -width / 2 : align == "right" ? -width : 0
                    if !stroke.isEmpty && strokeWidth > 0 {
                        ctx.setLineWidth(strokeWidth)
                        ctx.setTextDrawingMode(.stroke)
                        draw(ctx, line, x: offset, baseline: 0)
                    }
                    ctx.setTextDrawingMode(.fill)
                    draw(ctx, line, x: offset, baseline: 0)
                }
            }
        case "image":
            guard let image = assets.images[l.str("src")] else { return }
            ctx.addPath(Self.rounded(w, h, l.num("radius"))); ctx.clip()
            ctx.drawUpright(image, in: fitted(image, w, h, cover: l.str("fit") == "cover"))
        default: break
        }
    }

    static func shape(_ l: Layer) -> CGPath {
        let w = l.w, h = l.h
        switch l.type {
        case "rect": return rounded(w, h, l.num("radius"))
        case "ellipse": return CGPath(ellipseIn: CGRect(x: 0, y: 0, width: max(1, w), height: max(1, h)), transform: nil)
        default:
            let star = l.type == "star"
            let n = min(200, max(3, Int(min(200, star ? l.positive("numPoints", 5) : l.positive("sides", 6)))))
            let outer = min(w, h) / 2, inner = outer * l.positive("innerRadiusRatio", 0.45)
            let count = star ? n * 2 : n
            let path = CGMutablePath()
            path.addLines(between: (0..<count).map { i in
                let r = star && i % 2 == 1 ? inner : outer
                let a = Double(i) * 2 * .pi / Double(count) - .pi / 2
                return CGPoint(x: w / 2 + cos(a) * r, y: h / 2 + sin(a) * r)
            })
            path.closeSubpath()
            return path
        }
    }
}
