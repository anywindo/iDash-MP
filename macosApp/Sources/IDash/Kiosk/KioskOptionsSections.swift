import SwiftUI

struct KioskOptionsSections: View {
    @Environment(AppModel.self) private var app
    @Bindable var model: KioskModel
    let device: Device

    var body: some View {
        let active = model.isActive(device)
        Section {
            LabeledContent {
                HStack {
                    Pill(tr(active ? "kioskOptions.statusOn" : "kioskOptions.statusOff"), active ? .ok : .neutral)
                    if active { Button(tr("kioskOptions.resetHome"), action: reset) }
                    Button(tr(active ? "kioskOptions.exitMode" : "kioskOptions.enterMode")) { model.toggleKiosk(app) }
                }
                .disabled(app.busy)
            } label: {
                Labeled(tr("kioskOptions.statusLabel"), tr("kioskOptions.modeDesc"))
            }
        } header: { Text(tr("kioskOptions.modeTitle")) } footer: { Hint(tr("kioskOptions.modeFooter")) }

        Section {
            NumberRow(tr("kioskOptions.sessionTimer"), $model.value[number: "sessionDurationMinutes"], 0...120, hint: tr("kioskOptions.sessionTimerDesc"))
            NumberRow(tr("kioskOptions.maxPrints"), $model.value[number: "maxPrintCopies"], 0...20, hint: tr("kioskOptions.maxPrintsDesc"))
        } header: { Text(tr("kioskOptions.sessionTitle")) } footer: { Hint(tr("kioskOptions.sessionFooter")) }

        ForEach(app.config.kioskGroups) { group in
            let first = group == app.config.kioskGroups.first
            Section {
                ForEach(group.options) { option in
                    Toggle(isOn: $model.value[flag: option.key]) {
                        Labeled(model.key(option.label), model.key(option.label + "Desc"))
                    }
                }
            } header: {
                HStack {
                    Text(model.key(group.title))
                    Spacer()
                    if first { Button(tr("kioskShared.resetDefault")) { model.merge(app.config.kioskDefaults["options"] ?? [:]) }.buttonStyle(.link) }
                }
            } footer: {
                if first { Hint(tr("kioskOptions.accessFooter")) }
            }
        }
    }

    private func reset() {
        app.confirm(tr("kioskOptions.resetHomeTitle"), tr("kioskOptions.resetHomeDesc", ["device": device.name]), action: tr("kioskOptions.resetHome")) { [app, device] in
            app.mutate("POST", "/api/devices/\(device.id)/command", ["commandType": "reset_to_idle"], tr("kioskOptions.resetSent", ["device": device.name]))
        }
    }
}
