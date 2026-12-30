import SwiftUI

struct SyncStatusCard: View {
    @Environment(AppModel.self) private var app
    let devices: [Device]
    var body: some View {
        Card(title: tr("templates.syncStatus", ["count": devices.count]), footer: tr("templates.syncStatusDesc")) {
            if devices.isEmpty { Hint(tr("templates.noDevicesRegistered")) }
            ForEach(devices) { d in
                HStack(spacing: 10) {
                    Dot(online: d.online)
                    InfoRow(d.name, d.templateCounts) {
                        Button(tr("templates.syncBothWays"), systemImage: "arrow.triangle.2.circlepath") { app.syncTemplates([d.id]) }
                            .labelStyle(.iconOnly).help(tr("templates.syncBothWays")).disabled(app.busy)
                    }
                }
            }
        }
    }
}
