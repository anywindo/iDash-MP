import SwiftUI

struct DeviceHealthCard: View {
    let device: Device
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(device.name).fontWeight(.semibold).lineLimit(1)
                Spacer()
                Pill(tr(device.online ? "logs.online" : "logs.offline"), device.online ? .ok : .neutral)
            }
            Text(device.platform).foregroundStyle(.secondary)
            Grid(alignment: .leading, horizontalSpacing: 12, verticalSpacing: 2) {
                line("prints", "\(device.printCount)", "paper", device.paperRemaining.map { "~\($0)" } ?? "-")
                line("diskLabel", device.disk, "uptimeLabel", device.logUptime)
            }
        }
        .font(.callout)
        .padding(12)
        .frame(width: 300)
        .background(.quinary, in: .rect(cornerRadius: 10))
    }

    private func line(_ a: String, _ x: String, _ b: String, _ y: String) -> some View {
        GridRow {
            Text(tr("logs.\(a)")).foregroundStyle(.secondary)
            Text(x)
            Text(tr("logs.\(b)")).foregroundStyle(.secondary)
            Text(y)
        }
    }
}
