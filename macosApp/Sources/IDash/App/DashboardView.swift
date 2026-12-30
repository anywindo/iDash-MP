import SwiftUI

struct DashboardView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        @Bindable var app = app
        NavigationSplitView {
            Sidebar()
        } detail: {
            NavigationStack(path: $app.path) {
                DestinationView(destination: app.destination)
                    .navigationTitle(tr(app.destination.titleKey))
                    .navigationDestination(for: DeviceRoute.self) { DeviceDetailView(id: $0.id) }
            }
            .id(app.destination)
        }
    }
}
