import AppKit
import IDashCore

/// The editor surface. AppKit provides precise mouse, scroll, and keyboard handling.
final class CanvasView: NSView, NSMenuItemValidation {
    let model: EditorModel
    private let ruler: CGFloat = 22, pad: CGFloat = 36, reach: CGFloat = 26
    private var bitmap: CGImage?
    private var renderedRevision = -1

    private var monitor: Any?
    private var mode = DragMode.none
    private var start = CGPoint.zero
    private var moved = false
    private var hit: String?
    private var guideIndex = 0
    private var additive = false
    private var panOrigin = CGSize.zero

    init(model: EditorModel) {
        self.model = model
        super.init(frame: .zero)
        clipsToBounds = true
        registerForDraggedTypes([.fileURL])
        setAccessibilityElement(true)
        setAccessibilityRole(.layoutArea)
        setAccessibilityLabel(tr("editor.tools.ariaLabel"))
    }

    required init?(coder: NSCoder) { fatalError("CanvasView is created in code") }

    override var isFlipped: Bool { true }
    override var acceptsFirstResponder: Bool { true }
    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { true }

    override func viewDidMoveToWindow() {
        super.viewDidMoveToWindow()
        if let monitor { NSEvent.removeMonitor(monitor) }
        monitor = nil
        guard window != nil else { return }
        monitor = NSEvent.addLocalMonitorForEvents(matching: .keyDown) { [weak self] event in
            self?.handleShortcut(event) == true ? nil : event
        }
        Task { window?.initialFirstResponder = self; window?.makeFirstResponder(self) }
    }

    override func resetCursorRects() {
        if model.panTool { addCursorRect(bounds, cursor: .openHand) }
    }

    private var doc: EditorSnapshot { model.doc }
    private var inset: CGFloat { model.rulers ? ruler : 0 }

    private var scale: CGFloat {
        let w = max(1, bounds.width - inset - pad * 2), h = max(1, bounds.height - inset - pad * 2)
        return min(w / CGFloat(doc.width), h / CGFloat(doc.height)) * model.zoom
    }
    private var origin: CGPoint {
        let s = scale
        return CGPoint(x: inset + (bounds.width - inset - CGFloat(doc.width) * s) / 2 + model.pan.width,
                       y: inset + (bounds.height - inset - CGFloat(doc.height) * s) / 2 + model.pan.height)
    }
    private func toCanvas(_ p: CGPoint) -> CGPoint { CGPoint(x: (p.x - origin.x) / scale, y: (p.y - origin.y) / scale) }
    private func toScreen(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: origin.x + x * scale, y: origin.y + y * scale) }

    private func handle(_ l: Layer, _ dx: CGFloat, _ dy: CGFloat) -> CGPoint {
        let c = toScreen(l.x + l.w / 2, l.y + l.h / 2)
        let p = CGPoint(x: dx, y: dy).applying(CGAffineTransform(rotationAngle: l.rotation * .pi / 180))
        return CGPoint(x: c.x + p.x, y: c.y + p.y)
    }
    private func resizeHandle(_ l: Layer) -> CGPoint { handle(l, l.w * scale / 2, l.h * scale / 2) }
    private func rotateHandle(_ l: Layer) -> CGPoint { handle(l, 0, -l.h * scale / 2 - reach) }

    // MARK: Drawing

    override func draw(_ dirtyRect: NSRect) {
        guard let ctx = NSGraphicsContext.current?.cgContext else { return }
        ctx.setFillColor(NSColor.underPageBackgroundColor.cgColor)
        ctx.fill(bounds)
        if renderedRevision != model.revision || bitmap == nil {
            renderedRevision = model.revision
            let k = min(1, 2000 / CGFloat(max(doc.width, doc.height)))
            bitmap = Renderer(assets: model.assets).render(doc, scale: k, frameOpacity: model.frameOpacity, preview: model.preview)
        }
        let accent = NSColor(srgbRed: 0.45, green: 0.22, blue: 1, alpha: 1).cgColor
        let page = CGRect(origin: origin, size: CGSize(width: CGFloat(doc.width) * scale, height: CGFloat(doc.height) * scale))
        if let bitmap {
            ctx.scoped {
                ctx.setShadow(offset: CGSize(width: 0, height: -2), blur: 10, color: CGColor(gray: 0, alpha: 0.3))
                ctx.interpolationQuality = .high
                ctx.drawUpright(bitmap, in: page)
            }
        }
        let chosen = model.selected
        for l in chosen {
            ctx.scoped {
                let c = toScreen(l.x + l.w / 2, l.y + l.h / 2)
                ctx.translateBy(x: c.x, y: c.y)
                ctx.rotate(by: l.rotation * .pi / 180)
                let box = CGRect(x: -l.w * scale / 2, y: -l.h * scale / 2, width: l.w * scale, height: l.h * scale)
                ctx.setStrokeColor(accent); ctx.setLineWidth(1.5)
                if l.locked { ctx.setLineDash(phase: 0, lengths: [6, 4]) }
                ctx.stroke(box)
                if chosen.count == 1 && !l.locked && !model.panTool {
                    let knob = CGPoint(x: 0, y: box.minY - reach)
                    ctx.strokeLineSegments(between: [CGPoint(x: 0, y: box.minY), knob])
                    ctx.setFillColor(.white)
                    for p in [knob, CGPoint(x: box.maxX, y: box.maxY)] {
                        let r = CGRect(x: p.x - 5.5, y: p.y - 5.5, width: 11, height: 11)
                        ctx.fillEllipse(in: r); ctx.strokeEllipse(in: r)
                    }
                }
            }
        }
        func line(_ g: Guide, _ color: CGColor) {
            let p = toScreen(g.pos, g.pos)
            ctx.setStrokeColor(color); ctx.setLineWidth(1)
            ctx.strokeLineSegments(between: g.vertical ? [CGPoint(x: p.x, y: 0), CGPoint(x: p.x, y: bounds.height)] : [CGPoint(x: 0, y: p.y), CGPoint(x: bounds.width, y: p.y)])
        }
        doc.guides.forEach { line($0, RGBA(argb: 0xFF06_B6D4).cg) }
        doc.snapGuides.forEach { line($0, RGBA(argb: 0xFFEC_4899).cg) }
        if model.rulers { drawRulers(ctx, accent) }
    }

    private func drawRulers(_ ctx: CGContext, _ accent: CGColor) {
        ctx.setFillColor(NSColor.windowBackgroundColor.cgColor)
        ctx.fill([CGRect(x: 0, y: 0, width: bounds.width, height: ruler), CGRect(x: 0, y: 0, width: ruler, height: bounds.height)])
        let ink = NSColor.secondaryLabelColor
        let attrs: [NSAttributedString.Key: Any] = [.font: NSFont.systemFont(ofSize: 9), .foregroundColor: ink]
        let (steps, ppu): ([Double], Double) = switch model.rulerUnit {
        case "mm": ([5, 10, 20, 50, 100], Double(doc.dpi) / 25.4)
        case "in": ([0.25, 0.5, 1, 2, 5], Double(doc.dpi))
        default: ([25, 50, 100, 200, 500, 1000], 1)
        }
        let step = steps.first { $0 * ppu * scale >= 56 } ?? steps[steps.count - 1]
        let gap = max(20, step * ppu * scale)
        func label(_ i: Int) -> NSString { (Double(i) * step).formatted(.number.grouping(.never).precision(.fractionLength(0...2))) as NSString }
        ctx.setStrokeColor(ink.cgColor); ctx.setLineWidth(0.75)
        ctx.strokeLineSegments(between: [CGPoint(x: 0, y: ruler), CGPoint(x: bounds.width, y: ruler), CGPoint(x: ruler, y: 0), CGPoint(x: ruler, y: bounds.height)])
        let o = origin
        var i = Int(((ruler - o.x) / gap).rounded(.up))
        while o.x + CGFloat(i) * gap < bounds.width {
            let x = o.x + CGFloat(i) * gap
            ctx.strokeLineSegments(between: [CGPoint(x: x, y: ruler * 0.5), CGPoint(x: x, y: ruler)])
            label(i).draw(at: CGPoint(x: x + 3, y: 1), withAttributes: attrs)
            i += 1
        }
        i = Int(((ruler - o.y) / gap).rounded(.up))
        while o.y + CGFloat(i) * gap < bounds.height {
            let y = o.y + CGFloat(i) * gap
            ctx.strokeLineSegments(between: [CGPoint(x: ruler * 0.5, y: y), CGPoint(x: ruler, y: y)])
            ctx.scoped {
                ctx.translateBy(x: 1, y: y - 3); ctx.rotate(by: -.pi / 2)
                label(i).draw(at: .zero, withAttributes: attrs)
            }
            i += 1
        }
        let corner = CGRect(x: 0, y: 0, width: ruler, height: ruler)
        ctx.setFillColor(NSColor.windowBackgroundColor.cgColor); ctx.fill(corner)
        ctx.setFillColor(CGColor(srgbRed: 0.45, green: 0.22, blue: 1, alpha: 0.18)); ctx.fill(corner)
        let unit = model.rulerUnit as NSString
        let size = unit.size(withAttributes: attrs)
        unit.draw(at: CGPoint(x: (ruler - size.width) / 2, y: (ruler - size.height) / 2), withAttributes: attrs)
    }

    // MARK: Mouse

    private func point(_ e: NSEvent) -> CGPoint { convert(e.locationInWindow, from: nil) }
    private func near(_ a: CGPoint, _ b: CGPoint, _ r: CGFloat = 12) -> Bool { hypot(a.x - b.x, a.y - b.y) < r }
    private func layer(at p: CGPoint) -> String? {
        let c = toCanvas(p)
        return model.bridge.hit(x: c.x, y: c.y, slop: 4 / scale)
    }

    override func mouseDown(with e: NSEvent) {
        window?.makeFirstResponder(self)
        guard model.canAct else { return }
        if e.modifierFlags.contains(.control) { return rightMouseDown(with: e) }
        if moved { model.bridge.endDrag(); model.refresh() }
        start = point(e); moved = false; panOrigin = model.pan
        additive = !e.modifierFlags.intersection([.shift, .command]).isEmpty
        let one = model.selected.count == 1 ? model.selected.first.flatMap { !$0.locked && $0.visible && !model.panTool ? $0 : nil } : nil
        hit = model.panTool ? nil : layer(at: start)

        if e.clickCount == 2, let id = hit, let l = model.layer(id), l.type == "text" {
            model.perform("select", ["id": .string(id)])
            model.editingText = l
            mode = .none
            return
        }
        if model.rulers && (start.x < ruler || start.y < ruler) {
            if start.x < ruler && start.y < ruler {
                model.rulerUnit = model.rulerUnit == "px" ? "mm" : model.rulerUnit == "mm" ? "in" : "px"
                mode = .none
                return
            }
            let vertical = start.x < ruler, c = toCanvas(start)
            guideIndex = doc.guides.count
            model.setGuides(doc.guides + [Guide(vertical: vertical, pos: vertical ? c.x : c.y)])
            mode = .guide
        } else if let one, near(resizeHandle(one), start) {
            hit = one.id; mode = .resize
        } else if let one, near(rotateHandle(one), start) {
            hit = one.id; mode = .rotate
        } else if hit != nil {
            mode = .move
        } else if !model.panTool, let g = doc.guides.firstIndex(where: { g in
            let s = toScreen(g.pos, g.pos)
            return abs(g.vertical ? s.x - start.x : s.y - start.y) < 8
        }) {
            if e.clickCount == 2 { var list = doc.guides; list.remove(at: g); model.setGuides(list); mode = .none; return }
            guideIndex = g; mode = .guide
        } else {
            mode = .pan
        }
    }

    override func mouseDragged(with e: NSEvent) {
        guard mode != .none else { return }
        let p = point(e)
        if !moved {
            guard !near(p, start, 3) else { return }
            moved = true
            if let hit, [.move, .resize, .rotate].contains(mode) {
                if mode == .move && !doc.selection.contains(hit) { model.perform("select", ["id": .string(hit), "additive": .bool(additive)]) }
                model.bridge.beginDrag(id: hit)
            }
            if mode == .pan { NSCursor.closedHand.set() }
        }
        let now = toCanvas(p), from = toCanvas(start)
        switch mode {
        case .pan: model.pan = CGSize(width: panOrigin.width + p.x - start.x, height: panOrigin.height + p.y - start.y)
        case .guide:
            var list = doc.guides
            guard list.indices.contains(guideIndex) else { return }
            list[guideIndex].pos = (list[guideIndex].vertical ? now.x : now.y).rounded()
            model.setGuides(list)
        case .rotate: model.bridge.drag(mode: "rotate", x: now.x, y: now.y, threshold: 0); model.refresh()
        case .move, .resize:
            let threshold = model.snap && !e.modifierFlags.contains(.option) ? 8 / scale : 0
            model.bridge.drag(mode: mode.rawValue, x: now.x - from.x, y: now.y - from.y, threshold: threshold)
            model.refresh()
        case .none: break
        }
    }

    override func mouseUp(with e: NSEvent) {
        defer { mode = .none }
        let p = point(e)
        let onRuler = model.rulers && (p.x < ruler || p.y < ruler)
        defer { moved = false }
        if moved { model.bridge.endDrag(); model.refresh(); if model.panTool { NSCursor.openHand.set() } }
        if mode == .guide && onRuler && doc.guides.indices.contains(guideIndex) {
            var list = doc.guides; list.remove(at: guideIndex); model.setGuides(list)
        }
        if !moved && !model.panTool && !onRuler && (mode == .move || mode == .pan || mode == .guide) {
            model.perform("select", ["id": JSONValue(hit), "additive": .bool(additive)])
        }
    }

    override func otherMouseDragged(with e: NSEvent) {
        model.pan = CGSize(width: model.pan.width + e.deltaX, height: model.pan.height + e.deltaY)
    }

    override func menu(for e: NSEvent) -> NSMenu? {
        window?.makeFirstResponder(self)
        guard model.canAct else { return nil }
        let id = layer(at: point(e))
        if !(id.map(doc.selection.contains) ?? false) { model.perform("select", ["id": JSONValue(id)]) }
        guard id != nil || doc.canPaste else { return nil }
        let menu = NSMenu()
        for group in LayerAction.available(model) {
            if !menu.items.isEmpty { menu.addItem(.separator()) }
            for action in group {
                let item = menu.addItem(withTitle: action.title, action: #selector(runAction(_:)), keyEquivalent: "")
                item.target = self
                item.representedObject = action.rawValue
            }
        }
        return menu
    }

    @objc private func runAction(_ item: NSMenuItem) {
        (item.representedObject as? String).flatMap(LayerAction.init)?.run(model)
    }

    // MARK: Zoom

    private func zoom(by factor: CGFloat, at p: CGPoint) {
        let anchor = toCanvas(p)
        model.zoom = min(8, max(0.5, model.zoom * factor))
        let after = toScreen(anchor.x, anchor.y)
        model.pan = CGSize(width: model.pan.width + p.x - after.x, height: model.pan.height + p.y - after.y)
    }

    override func magnify(with e: NSEvent) { zoom(by: 1 + e.magnification, at: point(e)) }

    override func smartMagnify(with e: NSEvent) {
        if model.zoom == 1 { zoom(by: 2, at: point(e)) } else { model.fit() }
    }

    /// Trackpads pan and pinch; a mouse wheel zooms. Command or Option always zooms.
    override func scrollWheel(with e: NSEvent) {
        let modified = !e.modifierFlags.intersection([.command, .option]).isEmpty
        if e.hasPreciseScrollingDeltas {
            if modified { zoom(by: exp(e.scrollingDeltaY * 0.01), at: point(e)) }
            else { model.pan = CGSize(width: model.pan.width + e.scrollingDeltaX, height: model.pan.height + e.scrollingDeltaY) }
        } else if e.modifierFlags.contains(.shift) || abs(e.scrollingDeltaX) > abs(e.scrollingDeltaY) {
            model.pan = CGSize(width: model.pan.width + (e.scrollingDeltaX + e.scrollingDeltaY) * 20, height: model.pan.height)
        } else {
            zoom(by: exp(min(3, max(-3, e.scrollingDeltaY)) * 0.08), at: point(e))
        }
    }

    // MARK: Drop

    override func draggingEntered(_ sender: any NSDraggingInfo) -> NSDragOperation { model.canAct ? .copy : [] }

    override func performDragOperation(_ sender: any NSDraggingInfo) -> Bool {
        guard let url = (sender.draggingPasteboard.readObjects(forClasses: [NSURL.self], options: [.urlReadingFileURLsOnly: true]) as? [URL])?.first else { return false }
        model.placeImage(url)
        return true
    }

    // MARK: Keyboard

    @objc func undo(_ sender: Any?) { model.perform("undo") }
    @objc func redo(_ sender: Any?) { model.perform("redo") }
    @objc func copy(_ sender: Any?) { model.perform("copy") }
    @objc func paste(_ sender: Any?) { model.perform("paste") }
    @objc func delete(_ sender: Any?) { model.perform("delete", ["unlocked": true]) }
    override func selectAll(_ sender: Any?) { model.perform("selectAll") }

    func validateMenuItem(_ item: NSMenuItem) -> Bool {
        guard model.canAct else { return false }
        switch item.action {
        case #selector(undo(_:)): return doc.canUndo
        case #selector(redo(_:)): return doc.canRedo
        case #selector(copy(_:)), #selector(delete(_:)): return !doc.selection.isEmpty
        case #selector(paste(_:)): return doc.canPaste
        case #selector(runAction(_:)): return (item.representedObject as? String).flatMap(LayerAction.init)?.enabled(model) ?? false
        default: return true
        }
    }

    /// Routes canvas shortcuts whenever the editor window has focus outside a text field.
    private func handleShortcut(_ e: NSEvent) -> Bool {
        guard model.canAct, let window, e.window === window, window.attachedSheet == nil, !isHiddenOrHasHiddenAncestor,
              !(window.firstResponder is NSText) else { return false }
        if e.modifierFlags.contains(.command) {
            let shift = e.modifierFlags.contains(.shift)
            switch e.charactersIgnoringModifiers?.lowercased() ?? "" {
            case "z": model.perform(shift ? "redo" : "undo")
            case "y": model.perform("redo")
            case "c": model.perform("copy")
            case "v": model.perform("paste")
            case "d": model.perform("duplicate")
            case "g": model.perform(shift ? "ungroup" : "group")
            case "a": model.perform("selectAll")
            case "+": model.zoomIn()
            case "]": LayerAction.bringForward.run(model)
            case "[": LayerAction.sendBackward.run(model)
            default: return false
            }
            return true
        }
        guard e.modifierFlags.intersection([.control, .option]).isEmpty else { return false }
        let step = JSONValue(e.modifierFlags.contains(.shift) ? 10 : 1)
        let back = JSONValue(e.modifierFlags.contains(.shift) ? -10 : -1)
        let none = doc.selection.isEmpty
        // Lists and sliders keep their own arrow and return keys.
        let ownsNavigation = window.firstResponder === self || window.firstResponder === window
        switch e.keyCode {
        case 51 where !none, 117 where !none: delete(nil)
        case 123 where ownsNavigation && !none: model.perform("nudge", ["dx": back, "dy": 0])
        case 124 where ownsNavigation && !none: model.perform("nudge", ["dx": step, "dy": 0])
        case 125 where ownsNavigation && !none: model.perform("nudge", ["dx": 0, "dy": step])
        case 126 where ownsNavigation && !none: model.perform("nudge", ["dx": 0, "dy": back])
        case 53 where !none: model.perform("select")
        case 36 where ownsNavigation, 76 where ownsNavigation:
            guard let one = model.single, one.type == "text" else { return false }
            model.editingText = one
        case _ where e.charactersIgnoringModifiers?.lowercased() == "h": model.panTool = true
        case _ where e.charactersIgnoringModifiers?.lowercased() == "v": model.panTool = false
        default: return false
        }
        return true
    }
}
