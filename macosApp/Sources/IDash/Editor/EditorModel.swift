import AppKit
import CoreText
import IDashCore
import Observation

@Observable
final class EditorModel {
    let app: AppModel
    @ObservationIgnored let bridge: EditorBridge
    @ObservationIgnored private let initialID: String?
    let isLocal: Bool

    private(set) var doc: EditorSnapshot
    private(set) var loaded = false
    private(set) var error: String?
    private(set) var working = false
    /// Bumped whenever the canvas bitmap needs redrawing.
    private(set) var revision = 0
    var sidePanel = "layers"

    @ObservationIgnored private(set) var assets = EditorAssets()
    @ObservationIgnored private var failed: Set<String> = []

    var showWizard: Bool
    var showSaved = false
    var editingText: Layer?
    var panTool = false
    var preview = true { didSet { revision += 1 } }
    var snap = true
    var rulers = true
    var rulerUnit = "px"
    var frameOpacity = 1.0 { didSet { revision += 1 } }
    var zoom = 1.0
    var pan = CGSize.zero

    var canAct: Bool { loaded && !working && !showWizard }
    var hasUnsavedWork: Bool { loaded && doc.dirty && doc.canUndo }
    var selected: [Layer] { doc.layers.filter { doc.selection.contains($0.id) } }
    var single: Layer? { selected.count == 1 ? selected[0] : nil }

    init(app: AppModel, scope: String, id: String?) {
        self.app = app
        initialID = id
        isLocal = scope == "local"
        showWizard = id == nil
        bridge = app.core.makeEditor(templateScope: scope)
        doc = Self.read(bridge)
        bridge.onNotice = { @Sendable [weak app] message in MainActor.assumeIsolated { app?.notify(message) } }
        load()
    }

    private static func read(_ bridge: EditorBridge) -> EditorSnapshot {
        do { return try JSONDecoder().decode(EditorSnapshot.self, from: Data(bridge.snapshot().utf8)) }
        catch { fatalError("Invalid editor snapshot: \(error)") }
    }

    func refresh() {
        let next = Self.read(bridge)
        guard next != doc else { return }
        if next.fits != doc.fits { fit() }
        let artwork = next.layers != doc.layers || next.frame != doc.frame || next.background != doc.background || next.width != doc.width || next.height != doc.height
        doc = next
        if artwork {
            revision += 1
            Task { await prepare() }
        }
    }

    func perform(_ command: String, _ args: JSONObject = [:]) {
        bridge.perform(command: command, args: args.encoded)
        refresh()
    }

    func load() {
        error = nil
        bridge.load(id: initialID) { @Sendable [weak self] failure in
            MainActor.assumeIsolated {
                guard let self else { return }
                if let failure { self.error = failure; return }
                self.loaded = true
                self.refresh()
                self.revision += 1
                Task { await self.prepare() }
            }
        }
    }

    func resolve(_ src: String) -> String { src.hasPrefix("blob:") ? bridge.resolve(src: src) : src }

    func prepare() async {
        let layers = doc.layers.flatMap(\.flattened)
        let sources = Set(layers.filter { $0.type == "image" }.map { $0.str("src") } + [doc.frame, EditorAssets.placeholder])
        var changed = false
        for src in sources where !src.isEmpty && assets.images[src] == nil && !failed.contains(src) {
            if let image = try? await ImageStore.shared.image(resolve(src)) { assets.images[src] = image; changed = true } else { failed.insert(src) }
        }
        for l in layers where l.type == "text" && assets.fonts[l.fontKey] == nil {
            var descriptor = FontLibrary.system(l.family, l.weight)
            if app.config.googleFonts.contains(l.family), let file = await FontLibrary.shared.file(l.family, l.weight) {
                descriptor = (CTFontManagerCreateFontDescriptorsFromURL(file as CFURL) as? [CTFontDescriptor])?.first ?? descriptor
            }
            assets.fonts[l.fontKey] = descriptor
            changed = true
        }
        if changed { revision += 1 }
    }

    func store(_ image: CGImage, for src: String) { assets.images[src] = image }

    func fit() { zoom = 1; pan = .zero }
    func zoomIn() { zoom = min(8, zoom * 1.25) }
    func zoomOut() { zoom = max(0.5, zoom / 1.25) }

    func leave() {
        bridge.onNotice = nil
        app.editor = nil
    }

    func requestLeave() {
        guard hasUnsavedWork else { leave(); return }
        app.confirm(tr("mobile.discardTitle"), tr("mobile.discardBody"), action: tr("mobile.discard"), destructive: true) { [self] in leave() }
    }

    func add(_ type: String) {
        panTool = false
        if type == "image" { pickImage() } else { perform("add", ["type": .string(type)]) }
    }

    // MARK: Bindings

    func layer(_ id: String) -> Layer? { doc.layers.first { $0.id == id } }

    func edit(_ id: String, _ key: String, _ value: JSONValue) {
        perform("edit", ["id": .string(id), "changes": .object([key: value])])
    }

    subscript(_ id: String, number key: String, fallback d: Double = 0) -> Double {
        get { layer(id)?.num(key, d) ?? d }
        set { if abs(newValue - (layer(id)?.num(key, d) ?? d)) > 0.0001 { edit(id, key, .number(newValue)) } }
    }
    subscript(_ id: String, text key: String, fallback d: String = "") -> String {
        get { layer(id)?.str(key, d) ?? d }
        set { if newValue != layer(id)?.str(key, d) { edit(id, key, .string(newValue)) } }
    }
    subscript(_ id: String, flag key: String) -> Bool {
        get { layer(id)?.bool(key) ?? false }
        set { edit(id, key, .bool(newValue)) }
    }
    subscript(opacity id: String) -> Double {
        get { ((layer(id)?.opacity ?? 1) * 100).rounded() }
        set { edit(id, "opacity", .number(min(100, max(0, newValue)) / 100)) }
    }

    var selection: Set<String> {
        get { Set(doc.selection) }
        set { perform("selection", ["ids": JSONValue(doc.layers.map(\.id).filter(newValue.contains))]) }
    }

    func set(_ key: String, _ value: JSONValue, coalesce: Bool = false) {
        var args: JSONObject = ["changes": .object([key: value])]
        if coalesce { args["key"] = .string(key) }
        perform("template", args)
    }

    subscript(field key: String, path: KeyPath<EditorSnapshot, String>) -> String {
        get { doc[keyPath: path] }
        set { if newValue != doc[keyPath: path] { set(key, .string(newValue), coalesce: true) } }
    }
    /// Tags keep their typed form so a trailing comma survives until the next tag.
    private var tagDraft = ""
    var tags: String {
        get {
            let parsed = tagDraft.split(separator: ",").compactMap { String($0).orNil }.joined(separator: ", ")
            return parsed == doc.tags ? tagDraft : doc.tags
        }
        set { tagDraft = newValue; set("tags", .string(newValue), coalesce: true) }
    }
    var preset: String { get { doc.presetId } set { if newValue != doc.presetId { perform("preset", ["id": .string(newValue)]) } } }
    var active: Bool { get { doc.isActive } set { set("isActive", .bool(newValue)) } }
    var targets: [String] { get { doc.targets } set { set("targets", JSONValue(newValue)) } }

    func setGuides(_ guides: [Guide]) {
        perform("guides", ["guides": .array(guides.map { ["vertical": .bool($0.vertical), "pos": .number($0.pos)] })])
    }

    // MARK: Saving

    func task(_ failure: String, _ work: @escaping () async throws -> Void) {
        guard !working else { return }
        working = true
        Task {
            defer { working = false; refresh() }
            do { try await work() }
            catch let error as CoreBridgeError { app.notify(error.message, failed: true) }
            catch { app.notify(tr(failure), failed: true) }
        }
    }

    func saveNow() { save(sync: false) }
    func saveAndSync() { save(sync: true) }

    func save(sync: Bool) {
        // Commit any field still being edited.
        NSApp.keyWindow?.makeFirstResponder(nil)
        guard loaded, !working else { return }
        guard doc.slotCount > 0 else { app.notify(tr("editor.toast.needSlot"), failed: true); return }
        task("editor.toast.saveFailed") { [self] in
            var baked: String?
            if doc.needsBake {
                await prepare()
                baked = try await Self.bake(doc, assets)
            }
            try await wait { bridge.save(baked: baked, done: $0) }
            refresh()
            app.refresh()
            app.notify(tr("editor.toast.saved"))
            if sync { try await syncDevices() } else { showSaved = true }
        }
    }

    func syncKiosks() { task("editor.toast.syncFailed") { [self] in try await syncDevices() } }

    private func syncDevices() async throws {
        let message: String = try await withCheckedThrowingContinuation { c in
            bridge.syncDevices { @Sendable message, error in
                if let message { c.resume(returning: message) } else { c.resume(throwing: CoreBridgeError(message: error ?? "")) }
            }
        }
        app.notify(message)
        app.refresh()
        showSaved = false
    }

    private func wait(_ start: (@escaping @Sendable (String?) -> Void) -> Void) async throws {
        try await withCheckedThrowingContinuation { (c: CheckedContinuation<Void, any Error>) in
            start { error in
                if let error { c.resume(throwing: CoreBridgeError(message: error)) } else { c.resume() }
            }
        }
    }

    @concurrent private nonisolated static func bake(_ doc: EditorSnapshot, _ assets: EditorAssets) async throws -> String {
        guard let image = Renderer(assets: assets).render(doc, bake: true) else { throw CoreError("Render failed") }
        return Bitmap.compressed(image, maxBytes: 4 * 1024 * 1024).0
    }
}
