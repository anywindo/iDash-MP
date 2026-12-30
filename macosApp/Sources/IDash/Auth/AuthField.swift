import SwiftUI

struct AuthField<Content: View>: View {
    let label: String
    var hint: String?
    @ContentBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label).font(.callout.weight(.medium))
            content.textFieldStyle(.roundedBorder).controlSize(.large).labelsHidden().autocorrectionDisabled()
            if let hint { Text(hint).font(.caption).foregroundStyle(.secondary) }
        }
    }
}
