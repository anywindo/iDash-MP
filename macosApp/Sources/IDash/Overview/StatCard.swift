import SwiftUI

struct StatCard: View {
    let stat: Stat
    let symbol: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(stat.label).foregroundStyle(.secondary)
                    Spacer()
                    Image(systemName: symbol).foregroundStyle(.tint)
                }
                Text(stat.value).font(.title.bold()).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
                Text(stat.hint).font(.callout).foregroundStyle(.secondary).lineLimit(2)
                Spacer(minLength: 0)
            }
            .padding(16)
            .frame(maxWidth: .infinity, minHeight: 120, alignment: .leading)
            .background(.quinary, in: .rect(cornerRadius: 12))
            .contentShape(.rect(cornerRadius: 12))
        }
        .buttonStyle(.plain)
    }
}
