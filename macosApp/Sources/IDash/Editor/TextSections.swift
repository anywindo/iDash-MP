import SwiftUI

struct TextSections: View {
    @Environment(EditorModel.self) private var model
    let id: String

    var body: some View {
        @Bindable var model = model
        Section {
            StackedField(label: tr("editor.inspector.text"), text: $model[id, text: "text", fallback: ""], multiline: true)
            OptionPicker(tr("editor.inspector.font"), $model[id, text: "fontFamily", fallback: "Inter"],
                         model.app.config.fonts.map { Option(id: $0, label: $0) })
            LayerNumber(id, "size", "fontSize", 8...300, 44)
            OptionPicker(tr("editor.inspector.weight"), $model[id, text: "fontWeight", fallback: "700"], [
                "400": tr("editor.inspector.weightRegular"), "600": tr("editor.inspector.weightSemibold"),
                "700": tr("editor.inspector.weightBold"), "800": tr("editor.inspector.weightExtraBold"),
            ])
            OptionPicker(tr("editor.inspector.textAlign"), $model[id, text: "align", fallback: "center"], [
                "left": tr("editor.inspector.alignLeftOption"), "center": tr("editor.inspector.alignCenterOption"),
                "right": tr("editor.inspector.alignRightOption"),
            ])
            LayerNumber(id, "letterSpacing", "letterSpacing", -50...200)
            LayerNumber(id, "lineHeight", "lineHeight", 0.6...3, 1.2, decimals: 2)
        }
        Section {
            LayerColor(id, "color", "color", "#111827")
            LayerColor(id, "outline", "stroke", empty: "none")
            LayerNumber(id, "strokeWidth", "strokeWidth", 0...20)
        }
    }
}
