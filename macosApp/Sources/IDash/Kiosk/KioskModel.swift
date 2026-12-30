import Foundation
import Observation

@Observable
final class KioskModel {
    let page: KioskPage
    private(set) var devices: [Device] = []
    private var selected: String?
    private var draft: JSONObject = [:]
    private(set) var dirty = false
    private var pending: JSONObject?
    /// Kiosk mode requested here but not yet reported by the device.
    var optimistic: [String: Bool] = [:]

    init(page: KioskPage) { self.page = page }

    var device: Device? { devices.first { $0.id == selected } }
    var selection: String {
        get { selected ?? "" }
        set { if newValue != selected { choose(newValue) } }
    }
    var value: JSONObject {
        get { draft }
        set { if newValue != draft { draft = newValue; dirty = true } }
    }

    func key(_ name: String, _ vars: [String: any CustomStringConvertible] = [:]) -> String { tr("\(page.prefix).\(name)", vars) }

    func receive(_ list: [Device]) {
        devices = list
        for d in list where optimistic[d.id] == d.kioskActive { optimistic[d.id] = nil }
        guard let device else {
            choose((list.first(where: \.online) ?? list.first)?.id)
            return
        }
        guard !dirty else { return }
        let incoming = device.settings ?? [:]
        // Keep showing what was sent until the kiosk reports it back.
        if let pending {
            guard Self.same(pending, incoming) else { return }
            self.pending = nil
        }
        draft = incoming
    }

    static func same(_ a: JSONObject, _ b: JSONObject) -> Bool {
        a.keys.allSatisfy { k in
            let x = a.str(k), y = b.str(k)
            if k.hasSuffix("Color") ? x.lowercased() == y.lowercased() : x == y { return true }
            if let p = Double(x), let q = Double(y) { return p == q }
            return false
        }
    }

    private func choose(_ id: String?) {
        selected = id
        discard()
    }

    func discard() {
        draft = device?.settings ?? [:]
        dirty = false
        pending = nil
    }

    func merge(_ other: JSONObject) { value.merge(other) { $1 } }

    func save(_ app: AppModel, all: Bool) {
        guard let device else { return }
        let targets = all ? devices.filter(\.online) : [device]
        guard !targets.isEmpty else { app.notify(tr("kioskShared.noOnlineDevices"), failed: true); return }
        let message = all ? key(page.verb + "Online", ["count": targets.count]) : key(page.verb + "Device", ["device": device.name])
        let edited = draft
        app.run { [self] in
            let result: PushResult = try await app.load("push", [
                "page": .string(page.rawValue), "ids": JSONValue(targets.map(\.id)), "payload": .object(edited), "success": .string(message),
            ])
            if selected == device.id {
                pending = result.payload
                if draft == edited { draft = result.payload; dirty = false }
            }
            return result.message
        }
    }

    func isActive(_ d: Device) -> Bool { optimistic[d.id] ?? d.kioskActive }

    func toggleKiosk(_ app: AppModel) {
        guard let d = device else { return }
        let next = !isActive(d)
        app.run({ [self] in optimistic[d.id] = next }) {
            let result: PushResult = try await app.load("push", [
                "slice": "kioskOptions", "ids": JSONValue([d.id]), "payload": ["kioskActive": .bool(next)],
                "success": .string(tr(next ? "kioskOptions.enterSent" : "kioskOptions.exitSent", ["device": d.name])),
            ])
            return result.message
        }
    }
}
