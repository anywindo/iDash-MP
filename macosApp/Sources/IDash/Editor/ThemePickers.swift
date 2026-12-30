import SwiftUI

struct ThemePickers: View {
    @Environment(AppModel.self) private var app
    @Binding var theme: String
    @Binding var style: String

    var body: some View {
        OptionPicker(tr("editor.settings.theme"), $theme, app.config.themes.map { Option(id: $0, label: tr("editor.themes.\($0)")) })
        OptionPicker(tr("editor.settings.colorStyle"), $style, app.config.colorStyles.map { Option(id: $0, label: tr("editor.colorStyles.\($0)")) })
    }
}
