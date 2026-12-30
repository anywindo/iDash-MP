import SwiftUI

struct ToolRail: View {
    @Environment(EditorModel.self) private var model

    var body: some View {
        ScrollView(.vertical) {
            VStack(spacing: 4) {
                RailButton(title: tr("editor.tools.select"), symbol: "cursorarrow", active: !model.panTool) { model.panTool = false }
                RailButton(title: tr("editor.tools.hand"), symbol: "hand.raised", active: model.panTool) { model.panTool = true }
                Divider().padding(.vertical, 4).frame(width: 24)
                ForEach(Layer.tools, id: \.self) { type in
                    RailButton(title: tr("editor.tools.\(type)"), symbol: Layer.symbol(type)) { model.add(type) }
                }
            }
            .padding(.vertical, 10)
            .frame(width: 48)
        }
        .scrollIndicators(.never)
        .accessibilityLabel(tr("editor.tools.ariaLabel"))
    }
}
