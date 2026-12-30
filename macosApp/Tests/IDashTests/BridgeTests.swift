import CoreGraphics
import Foundation
import IDashCore
import Testing
@testable import IDash

@MainActor
struct BridgeTests {
    let core = CoreBridge(store: MemoryStore(), readAsset: { Assets.text($0) })

    func call(_ method: String, _ args: JSONObject = [:]) async throws -> Data {
        Data(try await withCheckedThrowingContinuation { (c: CheckedContinuation<String, any Error>) in
            core.call(method: method, args: args.encoded) { result, error in
                if let result { c.resume(returning: result) } else { c.resume(throwing: CoreError(error ?? "")) }
            }
        }.utf8)
    }

    @discardableResult
    func load<T: Decodable>(_ type: T.Type, _ method: String, _ args: JSONObject = [:]) async throws -> T {
        let data = try await call(method, args)
        do { return try JSONDecoder().decode(T.self, from: data) }
        catch { Issue.record("\(method): \(error)"); throw error }
    }

    func snapshot(_ editor: EditorBridge) throws -> EditorSnapshot {
        try JSONDecoder().decode(IDash.EditorSnapshot.self, from: Data(editor.snapshot().utf8))
    }

    func openEditor(_ id: String? = nil) async throws -> EditorBridge {
        let editor = core.makeEditor(templateScope: "local")
        let error = await withCheckedContinuation { c in editor.load(id: id) { c.resume(returning: $0) } }
        #expect(error == nil)
        return editor
    }

    @Test func configCoversEveryOption() async throws {
        for language in ["en", "id"] {
            try await load([String: String].self, "preferences", ["language": .string(language)])
            let config = try await load(IDash.AppConfig.self, "config")
            let docs = LegalDocument.all(language)
            for slug in config.legalDocs { #expect(docs[slug] != nil, "\(slug)") }
            let keys = config.themes.map { "editor.themes.\($0)" } + config.colorStyles.map { "editor.colorStyles.\($0)" }
                + config.blendModes.map { "editor.blend.\($0)" } + config.presets.map(\.label)
                + config.remoteCommands.flatMap { ["devices.\($0.title)", "devices.\($0.desc)"] }
                + config.kioskGroups.flatMap { group in
                    ["kioskOptions.\(group.title)"] + group.options.flatMap { ["kioskOptions.\($0.label)", "kioskOptions.\($0.label)Desc"] }
                }
            for key in keys { #expect(config.strings[key] != nil, "\(language): \(key)") }
        }
    }

    @Test func editorRoundTrip() async throws {
        _ = try snapshot(core.makeEditor(templateScope: "local"))
        let editor = try await openEditor()
        let before = try snapshot(editor).layers.count
        editor.perform(command: "add", args: #"{"type":"rect"}"#)
        var doc = try snapshot(editor)
        #expect(doc.layers.count == before + 1 && doc.canUndo)
        let id = try #require(doc.selection.first)
        let layer = try #require(doc.layers.first { $0.id == id })
        #expect(editor.hit(x: layer.x + layer.w / 2, y: layer.y + layer.h / 2, slop: 0) == id)
        editor.beginDrag(id: id)
        editor.drag(mode: "move", x: 10, y: 10, threshold: 0)
        editor.endDrag()
        doc = try snapshot(editor)
        #expect(doc.layers.first { $0.id == id }?.x == layer.x + 10)
        editor.perform(command: "undo", args: "")
        #expect(try snapshot(editor).layers.first { $0.id == id }?.x == layer.x)

        // A 400x600 frame with one transparent window near the top.
        let ctx = try #require(Bitmap.context(400, 600))
        ctx.setFillColor(CGColor(gray: 0.2, alpha: 1)); ctx.fill(CGRect(x: 0, y: 0, width: 400, height: 600))
        ctx.clear(CGRect(x: 50, y: 350, width: 300, height: 200))
        let pixels = Bitmap.rgba(try #require(ctx.makeImage()), 400, 600)
        let raw = await withCheckedContinuation { c in editor.detectSlots(rgba: pixels, width: 400, height: 600) { c.resume(returning: $0) } }
        let found = try JSONDecoder().decode(IDash.Detection.self, from: Data(raw.utf8))
        #expect(found.slots.count == 1)
        let slot = try #require(found.slots.first)
        #expect(abs(slot[0] - 50) < 8 && abs(slot[1] - 50) < 8)
    }

    /// Decodes every screen's payload. Opt in with IDASH_TEST_SERVER=1 against a local test backend.
    @Test(.enabled(if: ProcessInfo.processInfo.environment["IDASH_TEST_SERVER"] != nil))
    func screensDecode() async throws {
        let built = IDashCore.AppConfig.shared
        for url in [built.SUPABASE_URL, built.DASH_API_URL] { try #require(["127.0.0.1", "localhost"].contains(URL(string: url)?.host())) }
        _ = try await call("signIn", ["email": "owner@studio.com", "password": "secret"])
        let account = try await load(IDash.Account.self, "boot")
        try await load(IDash.Account.self, "switchTenant", ["id": .string(account.tenant.id)])
        try await load(IDash.Overview.self, "overview")
        let devices = try await load([IDash.Device].self, "devices")
        let device = try #require(devices.first)
        try await load(IDash.DeviceDetail.self, "device", ["id": .string(device.id)])
        for page in ["Options", "Terms", "Branding"] { try await load([IDash.Device].self, "kiosk", ["page": .string(page)]) }
        try await load(IDash.PaymentList.self, "transactions")
        try await load(IDash.PaymentFilter.self, "filterTransactions")
        try await load(IDash.ExportFile.self, "csv")
        try await load(IDash.OutputList.self, "outputs")
        try await load(IDash.VoucherList.self, "vouchers")
        try await load(IDash.LogList.self, "logs")
        try await load(IDash.PaymentConfig.self, "payment")
        try await load([IDash.TeamMember].self, "team")
        let templates = try await load(IDash.TemplateList.self, "templates")
        for template in templates.local { _ = try snapshot(try await openEditor(template.id)) }
        let settings = try await load([IDash.Device].self, "kiosk", ["page": "Options"]).first?.settings ?? [:]
        try await load(IDash.PushResult.self, "push", ["ids": JSONValue([device.id]), "page": "Options", "success": "ok", "payload": .object(settings)])
    }
}
