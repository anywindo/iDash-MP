import SwiftUI

struct OutputCard: View {
    let output: PhotoOutput
    let selected: Bool
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            OutputImage(output: output).frame(height: 210)
            VStack(alignment: .leading, spacing: 4) {
                Text(output.name).fontWeight(.semibold)
                Group {
                    Text(output.device)
                    Text("\(output.media) · \(output.created)")
                }
                .font(.callout).foregroundStyle(.secondary)
                Pill(output.badge).padding(.top, 4)
            }
            .lineLimit(1)
            .padding(12)
        }
        .background(.quinary)
        .clipShape(.rect(cornerRadius: 12))
        .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(selected ? Color.brand : .clear, lineWidth: 2) }
        .contentShape(.rect)
    }
}
