import SwiftUI

struct FitPicker: View {
    @Environment(EditorModel.self) private var model
    let id: String
    let fallback: String

    var body: some View {
        @Bindable var model = model
        OptionPicker(tr("editor.inspector.fit"), $model[id, text: "fit", fallback: fallback],
                     ["cover": tr("editor.inspector.cover"), "contain": tr("editor.inspector.contain")])
    }
}
