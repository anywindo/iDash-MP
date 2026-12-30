import SwiftUI

struct PanelSection<Content: View>: View {
    let title: String
    var note: String?
    @ContentBuilder var content: Content

    var body: some View {
        Section {
            content
        } header: {
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                if let note { Text(note).font(.caption).fontWeight(.regular).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true) }
            }
        }
    }
}
