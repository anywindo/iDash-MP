import SwiftUI

struct PaperLevel: View {
    let device: Device
    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            if let remaining = device.paperRemaining {
                ProgressView(value: Double(remaining), total: Double(max(1, device.paperCapacity)))
                    .tint(device.lowPaper ? .red : .brand)
                Hint(tr("devices.paperRemaining", ["remaining": remaining, "capacity": device.paperCapacity]))
            } else {
                Hint(tr("devices.printedCount", ["count": device.printCount]))
            }
        }
    }
}
