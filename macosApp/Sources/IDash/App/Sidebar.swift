import SwiftUI

struct Sidebar: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        @Bindable var app = app
        List(selection: $app.selection) {
            ForEach(Destination.groups, id: \.0) { group, items in
                Section(tr(group)) {
                    ForEach(items) { item in
                        Label(tr(item.titleKey), systemImage: item.symbol).tag(item)
                    }
                }
            }
            Section {
                Label(tr(Destination.legal.titleKey), systemImage: Destination.legal.symbol).tag(Destination.legal)
            }
        }
        .navigationSplitViewColumnWidth(min: 210, ideal: 240, max: 320)
        .safeAreaInset(edge: .top) { AccountMenu() }
    }
}
