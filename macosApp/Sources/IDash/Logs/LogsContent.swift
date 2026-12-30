import SwiftUI

struct LogsContent: View {
    let list: LogList
    @State private var showingCommands = false
    @State private var query = ""
    @State private var device = "all"
    @State private var usageFilter = "all"
    @State private var commandFilter = "all"

    private func matches(_ id: String, _ text: String) -> Bool {
        (device == "all" || id == device) && (query.isBlank || text.localizedCaseInsensitiveContains(query.trimmed))
    }

    private func filters(_ all: [String], _ options: [Option]) -> [Option] {
        [Option(id: "all", label: "\(tr("logs.filterAll")) (\(all.count))")] +
            options.map { o in Option(id: o.id, label: "\(o.label) (\(all.filter { $0 == o.id }.count))") }
    }

    var body: some View {
        let logs = list.logs.filter { matches($0.deviceId, $0.search) && (usageFilter == "all" || $0.type == usageFilter) }
        let commands = list.commands.filter { matches($0.deviceId, $0.search) && (commandFilter == "all" || $0.status == commandFilter) }
        let devices = list.devices.filter { device == "all" || $0.id == device }
        VStack(spacing: 0) {
            if !devices.isEmpty {
                ScrollView(.horizontal) {
                    HStack(spacing: 12) { ForEach(devices, content: DeviceHealthCard.init) }.padding(.horizontal, 20).padding(.top, 16)
                }
                .scrollIndicators(.never)
            }
            FilterBar {
                Picker(tr("nav.items.logs"), selection: $showingCommands) {
                    Text(tr("logs.usageTab", ["count": logs.count])).tag(false)
                    Text(tr("logs.commandsTab", ["count": commands.count])).tag(true)
                }
                .pickerStyle(.segmented).fixedSize()
                OptionPicker(tr("logs.colDevice"), $device, [Option(id: "all", label: tr("logs.allDevices"))] + list.devices.map { Option(id: $0.id, label: $0.name) })
                    .frame(maxWidth: 200)
                if showingCommands {
                    OptionPicker(tr("logs.filterAll"), $commandFilter, filters(list.commands.filter { device == "all" || $0.deviceId == device }.map(\.status),
                        ["pending", "acknowledged", "expired"].map { Option(id: $0, label: tr("logs.status\($0.capitalized)")) }))
                } else {
                    OptionPicker(tr("logs.filterAll"), $usageFilter, filters(list.logs.filter { device == "all" || $0.deviceId == device }.map(\.type), list.types))
                }
                Spacer(minLength: 0)
            }
            .labelsHidden()
            .fixedSize(horizontal: false, vertical: true)
            Divider()
            if showingCommands {
                List(commands) { CommandRow(command: $0).padding(.vertical, 4) }
                    .overlay { if commands.isEmpty { EmptyMessage(title: tr("logs.emptyCommands"), symbol: "terminal") } }
            } else {
                List(logs) { log in InfoRow(log.summary, log.details) { Pill(log.badge) }.padding(.vertical, 4) }
                    .overlay { if logs.isEmpty { EmptyMessage(title: tr("logs.emptyUsage"), symbol: "clock") } }
            }
        }
        .navigationSubtitle(tr("logs.entriesShown", ["count": showingCommands ? commands.count : logs.count]))
        .searchable(text: $query, prompt: tr("logs.searchPlaceholder"))
    }
}
