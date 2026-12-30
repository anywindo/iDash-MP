import SwiftUI

@main
struct IDashApp: App {
    @NSApplicationDelegateAdaptor private var delegate: AppDelegate

    var body: some Scene {
        Window("iBooth Dash", id: "main") {
            RootView()
                .environment(delegate.model)
                .frame(minWidth: 960, minHeight: 640)
        }
        .defaultSize(width: 1280, height: 820)
        .commands { AppCommands(app: delegate.model) }

        Settings {
            PreferencesView().environment(delegate.model)
        }
    }
}
