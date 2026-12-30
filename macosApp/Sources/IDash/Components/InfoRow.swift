import SwiftUI

struct InfoRow<Trailing: View>: View {
    let title: String
    var detail: String?
    var symbol: String?
    var tone = Tone.neutral
    @ContentBuilder var trailing: Trailing

    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            if let symbol {
                Image(systemName: symbol)
                    .foregroundStyle(tone == .neutral ? Color.secondary : tone.color)
                    .frame(width: 20)
                    .accessibilityHidden(true)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).fontWeight(.medium)
                if let detail, !detail.isEmpty {
                    Text(detail).font(.callout).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
                }
            }
            Spacer(minLength: 8)
            trailing
        }
        .contentShape(.rect)
    }
}

extension InfoRow where Trailing == EmptyView {
    init(_ title: String, _ detail: String? = nil, symbol: String? = nil, tone: Tone = .neutral) {
        self.init(title: title, detail: detail, symbol: symbol, tone: tone) { EmptyView() }
    }
}

extension InfoRow {
    init(_ title: String, _ detail: String? = nil, symbol: String? = nil, tone: Tone = .neutral, @ContentBuilder trailing: () -> Trailing) {
        self.init(title: title, detail: detail, symbol: symbol, tone: tone, trailing: trailing)
    }
}
