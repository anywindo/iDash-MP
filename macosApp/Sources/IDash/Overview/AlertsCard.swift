import SwiftUI

struct AlertsCard: View {
    @Environment(AppModel.self) private var app
    let alerts: [OverviewAlert]

    var body: some View {
        Card(title: tr("overview.alertsTitle")) {
            if alerts.isEmpty { InfoRow(tr("overview.allClear"), tr("overview.allClearDesc"), symbol: "checkmark.circle.fill", tone: .ok) }
            ForEach(alerts) { alert in
                Button { app.destination = alert.payment ? .payment : .devices } label: {
                    InfoRow(alert.title, alert.detail, symbol: "exclamationmark.triangle.fill", tone: alert.tone) {
                        Image(systemName: "chevron.right").foregroundStyle(.tertiary)
                    }
                }
                .buttonStyle(.plain)
            }
        }
    }
}
