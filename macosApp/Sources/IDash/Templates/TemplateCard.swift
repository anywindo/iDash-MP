import SwiftUI

struct TemplateCard: View {
    @Environment(AppModel.self) private var app
    let template: TemplateSummary
    let scope: String
    let target: () -> Void

    private var path: String { (template.local ? "/api/tenant/templates/" : "/api/cloud-templates/") + template.id }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            TemplatePreview(width: template.width, height: template.height, background: template.background, frame: template.frame, slots: template.slots)
                .onTapGesture(count: 2, perform: edit)
            HStack {
                Text(template.name).font(.headline).lineLimit(1)
                Spacer()
                Pill(template.badge)
            }
            Text(template.details).font(.callout).foregroundStyle(.secondary).lineLimit(1)
            HStack {
                Button(tr("templates.edit"), systemImage: "pencil", action: edit).buttonStyle(.borderedProminent)
                Spacer()
                Group {
                    if template.local {
                        icon("templates.targetTitleAttr", "slider.horizontal.3", target)
                        icon("templates.duplicateTitle", "plus.square.on.square") { app.request("duplicateTemplate", ["id": .string(template.id), "name": .string(template.name)]) }
                        icon("templates.publishTitle", "icloud.and.arrow.up") { app.mutate("POST", path + "/publish", nil, tr("templates.publishSuccess")) }
                    } else {
                        icon("templates.copyToLocal", "square.and.arrow.down") { app.mutate("POST", path + "/copy-local", nil, tr("templates.copyLocalSuccess")) { app.templateScope = "local" } }
                    }
                    icon(template.local ? "templates.deleteTitle" : "templates.deleteCloudTitle", "trash", remove)
                }
                .labelStyle(.iconOnly)
                .buttonStyle(.borderless)
                .disabled(app.busy)
            }
        }
        .padding(12)
        .background(.quinary, in: .rect(cornerRadius: 12))
    }

    private func icon(_ key: String, _ symbol: String, _ action: @escaping () -> Void) -> some View {
        Button(tr(key), systemImage: symbol, action: action).help(tr(key)).frame(width: 24)
    }

    private func edit() { app.openEditor(scope, template.id) }

    private func remove() {
        let after = tr(template.local ? "templates.deleteDescLocalAfter" : "templates.deleteDescCloudAfter")
        app.confirm(tr("templates.deleteDialogTitle"), "\(tr("templates.deleteDescBefore")) \(template.name) \(after)",
                    action: tr("templates.deletePermanent"), destructive: true) { [app, path] in
            app.mutate("DELETE", path, nil, tr("templates.deleteSuccess"))
        }
    }
}
