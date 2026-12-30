import SwiftUI

struct KioskForm: View {
    @Environment(AppModel.self) private var app
    let devices: [Device]
    @State private var model: KioskModel

    init(page: KioskPage, devices: [Device]) {
        self.devices = devices
        let model = KioskModel(page: page)
        model.receive(devices)
        _model = State(initialValue: model)
    }

    var body: some View {
        @Bindable var model = model
        Group {
            if devices.isEmpty {
                ContentUnavailableView {
                    Label(tr("kioskShared.noDevicesTitle"), systemImage: "desktopcomputer")
                } description: {
                    Text(model.key("emptyDesc"))
                } actions: {
                    Button(tr("kioskShared.openDevices")) { app.destination = .devices }
                }
            } else if let device = model.device {
                Form {
                    Section {
                        OptionPicker(tr("kioskShared.targetDevice"), $model.selection, devices.map {
                            Option(id: $0.id, label: tr("kioskShared.deviceOption", ["name": $0.name, "status": tr($0.online ? "kioskShared.online" : "kioskShared.offline")]))
                        })
                        if device.reported != true { Hint(model.key("waitingHeartbeat")) }
                    }
                    switch model.page {
                    case .options: KioskOptionsSections(model: model, device: device)
                    case .terms: KioskTermsSection(model: model)
                    case .branding: BrandingSections(model: model)
                    }
                }
                .formStyle(.grouped)
                .safeAreaInset(edge: .bottom, spacing: 0) { KioskSaveBar(model: model, device: device) }
            }
        }
        .onChange(of: devices, initial: true) { model.receive(devices) }
    }
}
