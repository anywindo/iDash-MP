import SwiftUI

struct TemplatesContent: View {
    @Environment(AppModel.self) private var app
    let list: TemplateList
    @State private var search = ""
    @State private var preset = "all"
    @State private var target: TemplateSummary?

    var body: some View {
        @Bindable var app = app
        let local = app.templateScope == "local"
        let q = search.trimmed
        let items = (local ? list.local : list.cloud).filter { (preset == "all" || $0.presetId == preset) && (q.isEmpty || $0.search.localizedCaseInsensitiveContains(q)) }
        VStack(spacing: 0) {
            FilterBar {
                OptionPicker(tr("nav.items.templates"), $app.templateScope, [
                    "local": tr("templates.tabLocal", ["count": list.local.count]), "cloud": tr("templates.tabCloud", ["count": list.cloud.count]),
                ], segmented: true).fixedSize()
                OptionPicker(tr("templates.filterAria"), $preset, [Option(id: "all", label: tr("templates.allSizes"))] + app.config.presets.map { Option(id: $0.id, label: tr($0.label)) })
                    .fixedSize()
                Spacer(minLength: 0)
            }
            .labelsHidden()
            Divider()
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if local {
                        SyncStatusCard(devices: list.devices)
                    } else {
                        Hint("\(tr("templates.cloudInfoBefore")) \(tr("templates.copyToLocal")) \(tr("templates.cloudInfoAfter"))")
                    }
                    if items.isEmpty {
                        EmptyMessage(title: tr(local ? "templates.emptyLocalTitle" : "templates.emptyCloudTitle"),
                                     detail: tr(local ? "templates.emptyLocalDesc" : "templates.emptyCloudDesc"), symbol: "rectangle.3.group")
                            .padding(.top, 40)
                    }
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 280), spacing: 16)], spacing: 16) {
                        ForEach(items) { item in
                            TemplateCard(template: item, scope: local ? "local" : "cloud") { target = item }.id("\(app.templateScope)-\(item.id)")
                        }
                    }
                }
                .padding(20)
            }
        }
        .searchable(text: $search, prompt: tr("templates.searchPlaceholder"))
        .sheet(item: $target) { TargetSheet(template: $0, devices: list.devices.map { Option(id: $0.id, label: $0.name) }) }
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                if local {
                    Button(tr(app.busy ? "templates.syncing" : "templates.syncBothWays"), systemImage: "arrow.triangle.2.circlepath") { app.syncTemplates() }
                        .help(tr("templates.syncBothWays"))
                        .disabled(app.busy || list.devices.isEmpty)
                }
                let create = tr(local ? "templates.createLocal" : "templates.createCloud")
                Button(create, systemImage: "plus") { app.openEditor(app.templateScope, nil) }.help(create)
            }
        }
    }
}
