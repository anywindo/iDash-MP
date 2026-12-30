import Foundation
import IDashCore
import Observation

@Observable
final class AppModel {
    @ObservationIgnored let core: CoreBridge
    @ObservationIgnored private var configTask: Task<Void, Never>?
    @ObservationIgnored private var bootTask: Task<Void, Never>?
    @ObservationIgnored private var toastTask: Task<Void, Never>?
    @ObservationIgnored private(set) var config: AppConfig!

    private(set) var phase = AppPhase.loading
    private(set) var account = Account(userId: "", email: "", isOwner: false, tenant: Tenant(
        id: "", name: "", price: 0, reprintPrice: nil, expiry: 300, alerts: false, webhook: "", chatId: "", threshold: 15), memberships: [])
    private(set) var busy = false
    private(set) var revision = 0
    @ObservationIgnored private(set) var manualRefreshes = 0
    private(set) var changes: [String: Int] = [:]
    private(set) var rememberedEmail = ""
    var toast: Toast?
    var confirmation: Confirmation?

    var theme = "system" {
        didSet { Desktop.apply(theme: theme); if oldValue != theme { send("preferences", ["theme": .string(theme)]) } }
    }
    var sound = true {
        didSet { if oldValue != sound { send("preferences", ["sound": .bool(sound)]) } }
    }
    var language: String {
        get { Localizer.shared.language }
        set { setLanguage(newValue) }
    }

    var destination = Destination.overview { didSet { if oldValue != destination { path = [] } } }
    var selection: Destination? {
        get { destination }
        set { if let newValue { destination = newValue } }
    }
    var path: [DeviceRoute] = []
    var editor: EditorModel?
    var templateScope = "local"

    var tenant: Tenant { account.tenant }

    init() {
        core = CoreBridge(store: MacStore(), readAsset: { @Sendable path in Assets.text(path) })
        configTask = Task {
            do {
                let loaded: AppConfig = try await load("config")
                config = loaded
                Localizer.shared.language = loaded.language
                Localizer.shared.strings = loaded.strings
                rememberedEmail = loaded.email
                theme = loaded.theme
                sound = loaded.sound
            } catch { fatalError("Core configuration failed: \(error)") }
        }
        observe()
    }

    private func observe() {
        // The bridge delivers every callback on the main queue.
        core.observe(onSession: { @Sendable [weak self] user in
            MainActor.assumeIsolated { self?.sessionChanged(user) }
        }, onChange: { @Sendable [weak self] table in
            MainActor.assumeIsolated { self?.changes[table, default: 0] += 1 }
        })
    }

    private func sessionChanged(_ user: String?) {
        bootTask?.cancel()
        destination = .overview
        path = []
        editor = nil
        confirmation = nil
        phase = .loading
        bootTask = Task {
            await configTask?.value
            if Task.isCancelled { return }
            if user == nil { phase = .signedOut } else { await start() }
        }
    }

    func boot() {
        bootTask?.cancel()
        bootTask = Task { await start() }
    }

    private func start() async {
        phase = .loading
        do {
            let raw = try await call("boot")
            let result = try JSONDecoder().decode(BootResult.self, from: raw)
            try Task.checkCancellation()
            if result.needsLegal { phase = .needsLegal; return }
            account = try JSONDecoder().decode(Account.self, from: raw)
            phase = .ready
        } catch {
            if !Task.isCancelled { phase = .failed(error.localizedDescription) }
        }
    }

    func call(_ method: String, _ args: JSONObject = [:]) async throws -> Data {
        let encoded = args.encoded
        let reply: String = try await withCheckedThrowingContinuation { continuation in
            core.call(method: method, args: encoded) { @Sendable result, error in
                if let result { continuation.resume(returning: result) }
                else { continuation.resume(throwing: CoreError(error ?? "Unknown error")) }
            }
        }
        return Data(reply.utf8)
    }

    func load<T: Decodable & Sendable>(_ method: String, _ args: JSONObject = [:]) async throws -> T {
        let data = try await call(method, args)
        return try await Self.decode(data)
    }

    @concurrent private nonisolated static func decode<T: Decodable & Sendable>(_ data: Data) async throws -> T {
        try JSONDecoder().decode(T.self, from: data)
    }

    func send(_ method: String, _ args: JSONObject = [:]) {
        Task {
            do { _ = try await call(method, args) } catch { notify(error.localizedDescription, failed: true) }
        }
    }

    @discardableResult
    func api(_ method: String, _ path: String, _ body: JSONObject? = nil) async throws -> JSONObject {
        var args: JSONObject = ["method": .string(method), "path": .string(path)]
        if let body { args["body"] = .object(body) }
        return try await load("api", args)
    }

    /// Runs one mutation at a time, then reloads visible screens.
    func run(_ success: @escaping () -> Void = {}, _ work: @escaping () async throws -> String?) {
        guard !busy else { return }
        busy = true
        Task {
            defer { busy = false }
            do {
                let message = try await work()
                revision += 1
                if let message { notify(message) }
                success()
            } catch {
                notify(error.localizedDescription, failed: true)
            }
        }
    }

    func mutate(_ method: String, _ path: String, _ body: JSONObject? = nil, _ message: String, then: @escaping () -> Void = {}) {
        run(then) { [self] in
            try await api(method, path, body)
            return message
        }
    }

    func command(_ device: Device, _ type: String, _ payload: JSONObject = [:], password: String? = nil, then: @escaping () -> Void = {}) {
        var args: JSONObject = ["id": .string(device.id), "name": .string(device.name), "type": .string(type), "payload": .object(payload)]
        if let password { args["password"] = .string(password) }
        request("command", args, then: then)
    }

    /// Runs a bridge call whose result is the confirmation to show.
    func request(_ method: String, _ args: JSONObject = [:], then: @escaping () -> Void = {}) {
        run(then) { [self] in try await load(method, args) }
    }

    func saveTenant(_ body: JSONObject, _ message: String) {
        run { [self] in
            account = try await load("saveTenant", ["body": .object(body)])
            return message
        }
    }

    func switchTenant(_ id: String) {
        guard id != tenant.id else { return }
        Task {
            do {
                let next: Account = try await load("switchTenant", ["id": .string(id)])
                destination = .overview
                path = []
                editor = nil
                account = next
            } catch { notify(error.localizedDescription, failed: true) }
        }
    }

    private func setLanguage(_ value: String) {
        guard value != Localizer.shared.language else { return }
        Task {
            guard let strings: [String: String] = try? await load("preferences", ["language": .string(value)]) else { return }
            Localizer.shared.strings = strings
            Localizer.shared.language = value
            revision += 1
        }
    }

    func remember(email: String) {
        rememberedEmail = email
        send("preferences", ["email": .string(email)])
    }

    func refresh() { revision += 1 }

    func refreshManually() {
        manualRefreshes += 1
        revision += 1
    }

    func signOut() { send("signOut") }

    func confirmSignOut() {
        confirm(tr("nav.logoutAccount"), account.email, action: tr("common.logout"), destructive: true, perform: signOut)
    }

    func open(device id: String) { path.append(DeviceRoute(id: id)) }

    func copy(_ text: String, _ message: String) {
        Desktop.copy(text)
        notify(message)
    }

    func notify(_ text: String, failed: Bool = false) {
        toast = Toast(text: text, failed: failed)
        if sound { Desktop.chime() }
        toastTask?.cancel()
        toastTask = Task {
            try? await Task.sleep(for: .seconds(failed ? 8 : 4))
            if !Task.isCancelled { toast = nil }
        }
    }

    func confirm(_ title: String, _ message: String, action: String, destructive: Bool = false, perform: @escaping () -> Void) {
        confirmation = Confirmation(title: title, message: message, action: action, destructive: destructive, perform: perform)
    }
}

extension AppModel {
    func openEditor(_ scope: String, _ id: String?) {
        editor = EditorModel(app: self, scope: scope, id: id)
    }
}

extension AppModel {
    func update(_ device: Device, _ body: JSONObject, _ key: String, count: Int = 0, then: @escaping () -> Void = {}) {
        mutate("PATCH", "/api/devices/\(device.id)", body, tr("devices.\(key)", ["name": device.name, "count": count]), then: then)
    }
}
