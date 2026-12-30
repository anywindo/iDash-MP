import SwiftUI

struct TemplatePreview: View {
    let width: Int
    let height: Int
    var background = "#ffffff"
    let frame: String
    let slots: [[Double]]
    var boxHeight: CGFloat = 220

    var body: some View {
        let w = CGFloat(max(100, width)), h = CGFloat(max(100, height))
        Canvas { context, size in
            let s = size.width / w
            context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(RGBA.parse(background, fallback: .white).color))
            for r in slots where r.count >= 5 {
                let path = Path(roundedRect: CGRect(x: r[0] * s, y: r[1] * s, width: r[2] * s, height: r[3] * s), cornerRadius: r[4] * s)
                context.fill(path, with: .color(.brand.opacity(0.15)))
                context.stroke(path, with: .color(.brand.opacity(0.5)), lineWidth: 1)
            }
        }
        .overlay { if !frame.isEmpty { SourceImage(src: frame, label: tr("templates.framePreviewAlt"), maxDim: 800) } }
        .aspectRatio(w / h, contentMode: .fit)
        .shadow(color: .black.opacity(0.15), radius: 2, y: 1)
        .padding(14)
        .frame(maxWidth: .infinity)
        .frame(height: boxHeight)
        .background(.quaternary, in: .rect(cornerRadius: 8))
    }
}
