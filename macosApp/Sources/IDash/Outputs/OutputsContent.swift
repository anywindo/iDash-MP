import SwiftUI

struct OutputsContent: View {
    @Environment(AppModel.self) private var app
    let list: OutputList
    @State private var query = ""
    @State private var filter = "all"
    @State private var device = "all"
    @AppStorage("outputsGallery") private var gallery = true
    @State private var selection: String?
    @State private var inspecting = false

    private var shown: [PhotoOutput] {
        let q = query.trimmed
        return list.items.filter { o in
            (device == "all" || o.deviceId == device) && (filter == "all" || (filter == "active") == o.active) &&
            (q.isEmpty || [o.name, o.sessionId, o.device].contains { $0.localizedCaseInsensitiveContains(q) })
        }
    }

    var body: some View {
        let items = shown
        VStack(spacing: 0) {
            FilterBar {
                OptionPicker(tr("outputs.all"), $filter, ["all": tr("outputs.all"), "active": tr("outputs.active"), "expired": tr("outputs.expired")], segmented: true)
                    .labelsHidden().fixedSize()
                OptionPicker(tr("outputs.colDevice"), $device, [Option(id: "all", label: tr("outputs.allDevices"))] + list.devices)
                    .labelsHidden().frame(maxWidth: 200)
                Picker(tr("outputs.galleryAria"), selection: $gallery) {
                    Label(tr("outputs.galleryAria"), systemImage: "square.grid.2x2").tag(true)
                    Label(tr("outputs.listAria"), systemImage: "list.bullet").tag(false)
                }
                .pickerStyle(.segmented).labelsHidden().labelStyle(.iconOnly).fixedSize()
                Spacer()
                Text("\(tr("outputs.totalOutputs")) \(list.total) · \(tr("outputs.activeLinks")) \(list.active) · \(list.size)")
                    .font(.callout).foregroundStyle(.secondary).lineLimit(1)
            }
            Divider()
            if items.isEmpty {
                EmptyMessage(title: tr("outputs.emptyTitle"), detail: tr("outputs.emptyDesc"), symbol: "photo.on.rectangle")
            } else if gallery {
                ScrollView {
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 200), spacing: 16)], spacing: 16) {
                        ForEach(items) { o in
                            Button { selection = o.id; inspecting = true } label: { OutputCard(output: o, selected: selection == o.id) }
                                .buttonStyle(.plain)
                        }
                    }
                    .padding(20)
                }
            } else {
                List(items, selection: $selection) { o in
                    HStack(spacing: 12) {
                        OutputImage(output: o, compact: true, maxDim: 160).frame(width: 48, height: 48).clipShape(.rect(cornerRadius: 6))
                        InfoRow(o.name, "\(o.device) · \(o.media) · \(o.size) · \(o.created)") { Pill(o.badge) }
                    }
                    .padding(.vertical, 4)
                }
            }
        }
        .searchable(text: $query, prompt: tr("outputs.searchPlaceholder"))
        .onChange(of: selection) { if selection != nil { inspecting = true } }
        .inspector(isPresented: $inspecting) {
            Group {
                if let o = list.items.first(where: { $0.id == selection }) { OutputDetail(output: o) }
                else { EmptyMessage(title: tr("nav.items.outputs"), symbol: "photo") }
            }
            .inspectorColumnWidth(min: 300, ideal: 340, max: 460)
        }
        .toolbar {
            ToolbarItem {
                Button(tr("outputs.syncR2"), systemImage: "arrow.triangle.2.circlepath") { app.request("syncOutputs") }
                    .labelStyle(.titleAndIcon).disabled(app.busy)
            }
        }
    }
}
