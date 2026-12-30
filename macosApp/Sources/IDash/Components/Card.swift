import SwiftUI

struct Card<Content: View>: View {
    let title: String
    var action: String?
    var perform: () -> Void = {}
    var footer: String?
    @ContentBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(title).font(.headline)
                Spacer()
                if let action { Button(action, action: perform).buttonStyle(.link) }
            }
            VStack(alignment: .leading, spacing: 10) { content }
            if let footer { Text(footer).font(.caption).foregroundStyle(.secondary) }
            Spacer(minLength: 0)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.quinary, in: .rect(cornerRadius: 12))
    }
}
