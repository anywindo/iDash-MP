import SwiftUI

struct PreferencesView: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        @Bindable var app = app
        Form {
            OptionPicker(tr("mobile.language"), $app.language, ["id": "Bahasa Indonesia", "en": "English"])
            OptionPicker(tr("mobile.theme"), $app.theme, [
                "system": tr("mobile.system"), "light": tr("common.lightMode"), "dark": tr("common.darkMode"),
            ], segmented: true)
            Toggle(tr("mobile.sound"), isOn: $app.sound)
        }
        .formStyle(.grouped)
        .frame(width: 460)
        .fixedSize(horizontal: false, vertical: true)
    }
}
