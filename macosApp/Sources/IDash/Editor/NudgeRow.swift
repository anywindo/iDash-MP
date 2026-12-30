import SwiftUI

struct NudgeRow: View {
    @Environment(EditorModel.self) private var model
    @AppStorage("nudgeStep") private var step = 1

    var body: some View {
        HStack(spacing: 8) {
            Text(tr("mobile.nudge")).lineLimit(1)
            Spacer(minLength: 0)
            HStack(spacing: 8) {
                IconButton("←", "arrow.left") { nudge(-1, 0) }
                IconButton("↑", "arrow.up") { nudge(0, -1) }
                IconButton("↓", "arrow.down") { nudge(0, 1) }
                IconButton("→", "arrow.right") { nudge(1, 0) }
            }
            .buttonStyle(.borderless)
            .fixedSize()
            Button { step = step == 1 ? 10 : 1 } label: { Text(verbatim: "\(step) px").monospacedDigit() }
                .buttonStyle(.bordered).controlSize(.small).fixedSize()
        }
    }

    private func nudge(_ x: Int, _ y: Int) { model.perform("nudge", ["dx": JSONValue(x * step), "dy": JSONValue(y * step)]) }
}
