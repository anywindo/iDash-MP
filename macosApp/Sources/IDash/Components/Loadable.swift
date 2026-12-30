import SwiftUI

/// Loads screen data and reloads it after mutations, realtime changes, and on an interval.
struct Loadable<Value: Decodable & Sendable, Content: View>: View {
    @Environment(AppModel.self) private var app
    let method: String
    var args: JSONObject = [:]
    var id = ""
    var poll = 0
    var live: [String] = []
    @ContentBuilder var content: (Value) -> Content

    @State private var value: Value?
    @State private var error: String?
    @State private var shownManual = 0
    @State private var loadedID: String?

    var body: some View {
        Group {
            if let value, loadedID == id {
                content(value)
            } else if let error {
                ErrorView(message: error, retry: retry)
            } else {
                ProgressView(tr("common.loading")).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .task(id: LoadKey(id: id, revision: app.revision, changes: live.map { app.changes[$0, default: 0] }, poll: poll)) {
            await run()
        }
        .toolbar {
            ToolbarItem {
                Button(tr("mobile.refresh"), systemImage: "arrow.clockwise", action: app.refreshManually)
                    .help(tr("mobile.refresh"))
            }
        }
    }

    private func retry() {
        error = nil
        app.refresh()
    }

    private func run() async {
        if loadedID != id { value = nil; error = nil }
        var manual = value != nil && shownManual != app.manualRefreshes
        shownManual = app.manualRefreshes
        while !Task.isCancelled {
            do {
                let next: Value = try await app.load(method, args)
                if Task.isCancelled { return }
                value = next
                loadedID = id
                error = nil
            } catch {
                if Task.isCancelled { return }
                if value == nil { self.error = error.localizedDescription }
                else if manual { app.notify(error.localizedDescription, failed: true) }
            }
            manual = false
            guard poll > 0 else { return }
            try? await Task.sleep(for: .seconds(poll))
        }
    }
}
