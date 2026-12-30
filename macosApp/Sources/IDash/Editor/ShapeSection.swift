import SwiftUI

struct ShapeSection: View {
    @Environment(EditorModel.self) private var model
    let id: String
    let type: String

    var body: some View {
        @Bindable var model = model
        Section {
            OptionPicker(tr("editor.inspector.fillType"), $model[id, text: "fillType", fallback: "solid"],
                         ["solid": tr("editor.inspector.solid"), "gradient": tr("editor.inspector.linearGradient")])
            if model[id, text: "fillType"] == "gradient" {
                LayerNumber(id, "angle", "gradientAngle", -360...360, 45)
                LayerColor(id, "color1", "gradientColor1", "#6366f1")
                LayerColor(id, "color2", "gradientColor2", "#ec4899")
            } else {
                LayerColor(id, "fill", "fill", empty: "transparent")
            }
            LayerColor(id, "stroke", "stroke", empty: "none")
            LayerNumber(id, "strokeWidth", "strokeWidth", 0...40)
            switch type {
            case "rect": LayerNumber(id, "cornerRadius", "radius", 0...160)
            case "star":
                LayerNumber(id, "points", "numPoints", 3...24, 5)
                LayerNumber(id, "innerRatio", "innerRadiusRatio", 0.1...0.9, 0.45, decimals: 2)
            case "polygon": LayerNumber(id, "sides", "sides", 3...24, 6)
            default: EmptyView()
            }
        }
    }
}
