import SwiftUI

struct KioskSaveBar: View {
    @Environment(AppModel.self) private var app
    let model: KioskModel
    let device: Device

    var body: some View {
        VStack(spacing: 0) {
            Divider()
            HStack {
                if model.dirty {
                    Text("\(model.key("unsavedBefore")) \(device.name)\(model.key("unsavedAfter"))").foregroundStyle(.secondary).lineLimit(2)
                    Button(tr("kioskShared.discardChanges"), action: model.discard)
                }
                Spacer()
                if model.devices.count > 1 {
                    Button(tr("kioskShared.applyAllOnline")) { model.save(app, all: true) }.disabled(app.busy)
                }
                Button(tr(app.busy ? "kioskShared.sendingShort" : "kioskShared.applyToKiosk")) { model.save(app, all: false) }
                    .buttonStyle(.borderedProminent)
                    .keyboardShortcut("s")
                    .disabled(app.busy)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
        }
        .background(.bar)
    }
}
