import Foundation

extension AppModel {
    func syncTemplates(_ ids: [String]? = nil) {
        run { [self] in
            let res = try await api("POST", "/api/tenant/templates/sync", ids.map { ["deviceIds": JSONValue($0)] } ?? [:])
            // Kiosks report their templates shortly after receiving the sync.
            Task {
                try? await Task.sleep(for: .seconds(2.5)); refresh()
                try? await Task.sleep(for: .seconds(3.5)); refresh()
            }
            return tr("templates.syncSent", ["count": res.int("syncedDevices")])
        }
    }
}
