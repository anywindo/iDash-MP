import SwiftUI

struct SectionHeader: View {
    let title: String
    let action: String
    let perform: () -> Void
    var body: some View {
        HStack {
            Text(title)
            Spacer()
            Button(action, action: perform).buttonStyle(.link).fontWeight(.regular)
        }
    }
}
