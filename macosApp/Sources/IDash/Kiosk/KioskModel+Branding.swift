import Foundation

extension KioskModel {
    var accent: String {
        get { value.str("welcomeAccentColor") }
        set { merge(["welcomeAccentColor": .string(newValue), "mainUiAccentColor": .string(newValue)]) }
    }
    var overlay: Double {
        get { min(1, max(0, value.num("welcomeOverlayOpacity", 0.45))) }
        set { value["welcomeOverlayOpacity"] = .number((newValue * 100).rounded() / 100) }
    }
}
