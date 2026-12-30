import SwiftUI

struct WizardChoice: View {
    let title: String
    let detail: String
    let symbol: String
    var prominent = false
    var boxed = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            InfoRow(title, detail, symbol: symbol, tone: prominent ? .accent : .neutral) {
                Image(systemName: "chevron.right").foregroundStyle(.tertiary).accessibilityHidden(true)
            }
            .padding(boxed ? 14 : 4)
            .background(boxed ? AnyShapeStyle(.quinary) : AnyShapeStyle(.clear), in: .rect(cornerRadius: 10))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}
