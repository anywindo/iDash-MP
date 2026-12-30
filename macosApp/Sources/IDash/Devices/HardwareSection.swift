import SwiftUI

struct HardwareSection: View {
    @Environment(AppModel.self) private var app
    let device: Device
    @Binding var sheet: DeviceSheetKind?

    var body: some View {
        Section(tr("devices.hardwarePaper")) {
            row("camera", device.cameraLabel, "camera", device.camera, .camera)
            row("printer", device.printerLabel, "printer", device.printer, .printer)
            row("export", device.exportSummary, "square.and.arrow.up", nil, .export)
            PaperLevel(device: device).padding(.vertical, 4)
            LabeledContent(tr("devices.counter")) {
                HStack(spacing: 8) {
                    Button(tr("devices.reset"), action: reset).disabled(device.printCount == 0)
                    Button(tr("devices.refillRoll")) { sheet = .refill }.buttonStyle(.borderedProminent)
                    Button("−", systemImage: "minus") { step(-1) }.labelStyle(.iconOnly).disabled(device.printCount == 0)
                    Text("\(device.printCount)").monospacedDigit().foregroundStyle(.primary).frame(minWidth: 36)
                    Button("+", systemImage: "plus") { step(1) }.labelStyle(.iconOnly)
                }
                .disabled(app.busy)
            }
        }
    }

    private func row(_ key: String, _ detail: String, _ symbol: String, _ badge: StatusBadge?, _ kind: DeviceSheetKind) -> some View {
        Button { sheet = kind } label: {
            InfoRow(tr("devices.\(key)"), detail, symbol: symbol) {
                if let badge, !badge.text.isEmpty { Pill(badge) }
                Image(systemName: "chevron.right").foregroundStyle(.tertiary)
            }
        }
        .buttonStyle(.plain)
    }

    private func step(_ delta: Int) {
        let next = device.printCount + delta
        app.update(device, ["printCount": JSONValue(next)], delta > 0 ? "counterIncreased" : "counterDecreased", count: next)
    }

    private func reset() { app.update(device, ["printCount": 0], "counterReset") }
}
