import SwiftUI

struct BrandingSections: View {
    @Environment(AppModel.self) private var app
    @Bindable var model: KioskModel
    @State private var previewing = false

    var body: some View {
        Section {
            Toggle(tr("kioskBranding.enableWelcome"), isOn: $model.value[flag: "welcomeEnabled"])
            TextRow(label: tr("kioskBranding.titleLabel"), text: $model.value[text: "welcomeTitle"], limit: 120)
            TextRow(label: tr("kioskBranding.subtitleLabel"), text: $model.value[text: "welcomeSubtitle"], limit: 240)
            TextRow(label: tr("kioskBranding.buttonTextLabel"), text: $model.value[text: "welcomeButtonText"], limit: 80)
            BrandingImageRow(model: model, key: "welcomeLogoUrl", label: "customLogo", alt: "welcomeLogoAlt")
            OptionPicker(tr("kioskBranding.bgType"), $model.value[text: "welcomeBackgroundType"],
                         ["color": tr("kioskBranding.bgSolid"), "image": tr("kioskBranding.bgImage")], segmented: true)
            ColorRow(tr("kioskBranding.bgColor"), $model.value[text: "welcomeBackgroundColor"])
            ColorRow(tr("kioskBranding.accentColor"), $model.accent)
            ColorRow(tr("kioskBranding.textColor"), $model.value[text: "welcomeTextColor"])
            if model.value.str("welcomeBackgroundType") == "image" {
                BrandingImageRow(model: model, key: "welcomeBackgroundImage", label: "bgImageLabel", alt: "bgImageAlt", background: true)
                Slider(value: $model.overlay, in: 0...1) {
                    Text(tr("kioskBranding.overlayDarkness", ["percent": Int((model.overlay * 100).rounded())]))
                }
            }
            Button(tr("kioskBranding.preview"), systemImage: "eye") { previewing = true }
                .sheet(isPresented: $previewing) { WelcomePreview(settings: model.value) }
        } header: {
            SectionHeader(title: tr("kioskBranding.welcomeTitle"), action: tr("kioskShared.resetDefault")) { model.merge(app.config.kioskDefaults["welcome"] ?? [:]) }
        } footer: { Hint(tr("kioskBranding.welcomeFooter")) }

        Section {
            TextRow(label: tr("kioskBranding.brandName"), text: $model.value[text: "mainUiBrandName"], prompt: tr("kioskBranding.brandNamePlaceholder"), limit: 80)
            OptionPicker(tr("kioskBranding.themeLabel"), $model.value[text: "mainUiTheme"], [
                "inherit": tr("kioskBranding.themeInherit"), "light": tr("kioskBranding.themeLight"), "dark": tr("kioskBranding.themeDark"),
            ])
            BrandingImageRow(model: model, key: "mainUiLogoUrl", label: "headerLogo", alt: "headerLogoAlt")
        } header: {
            SectionHeader(title: tr("kioskBranding.mainUiTitle"), action: tr("kioskShared.resetDefault")) { model.merge(app.config.kioskDefaults["mainUi"] ?? [:]) }
        } footer: { Hint(tr("kioskBranding.mainUiFooter")) }
    }
}
