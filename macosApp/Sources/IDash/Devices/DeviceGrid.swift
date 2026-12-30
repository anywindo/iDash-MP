import SwiftUI

struct DeviceGrid: View {
    @Environment(AppModel.self) private var app
    let devices: [Device]
    @Binding var auto: Bool
    @State private var query = ""
    @State private var filter = DeviceFilter.all

    private var shown: [Device] {
        let q = query.trimmed
        return devices.filter { filter.matches($0) && (q.isEmpty || $0.name.localizedCaseInsensitiveContains(q) || $0.deviceId.localizedCaseInsensitiveContains(q)) }
    }

    var body: some View {
        if devices.isEmpty {
            EmptyMessage(title: tr("devices.noDevicesTitle"), detail: tr("overview.noKioskDesc"), symbol: "desktopcomputer")
        } else {
            VStack(spacing: 0) {
                FilterBar {
                    Picker(tr("nav.items.devices"), selection: $filter) {
                        ForEach(DeviceFilter.allCases) { f in
                            Text("\(tr("devices.\(f.rawValue)")) \(devices.filter(f.matches).count)").tag(f)
                        }
                    }
                    .pickerStyle(.segmented).labelsHidden().fixedSize()
                    Spacer()
                    Toggle(tr("devices.autoRefresh"), isOn: $auto)
                        .toggleStyle(.switch).controlSize(.small)
                        .help(auto ? tr("devices.autoRefreshEvery", ["seconds": 15]) : tr("devices.autoRefreshOff"))
                }
                Divider()
                if shown.isEmpty {
                    EmptyMessage(title: tr("devices.noMatchTitle"), detail: tr("devices.noMatchDesc"), symbol: "magnifyingglass")
                } else {
                    ScrollView {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 320), spacing: 16)], spacing: 16) {
                            ForEach(shown, content: DeviceCard.init)
                        }
                        .padding(20)
                    }
                }
            }
            .searchable(text: $query, prompt: tr("devices.searchPlaceholder"))
            .toolbar {
                if devices.count > 1 {
                    ToolbarItem {
                        Menu(tr("devices.maintenanceAria"), systemImage: "wrench.and.screwdriver") {
                            Button(tr("devices.activateAll")) { fleet(false) }.disabled(!devices.contains { $0.maintenance })
                            Button(tr("devices.maintainAll")) { fleet(true) }.disabled(!devices.contains { !$0.maintenance })
                        }
                        .disabled(app.busy)
                    }
                }
            }
        }
    }

    private func fleet(_ on: Bool) {
        let state = on ? "On" : "Off"
        let ids = devices.filter { $0.maintenance != on }.map(\.id)
        app.confirm(tr("devices.confirmFleet\(state)Title"), tr("devices.confirmFleet\(state)Desc"), action: tr("devices.confirmContinue")) { [app] in
            app.request("fleet", ["on": .bool(on), "ids": JSONValue(ids)])
        }
    }
}
