import Foundation

enum KioskPage: String {
    case options = "Options", terms = "Terms", branding = "Branding"

    var prefix: String {
        switch self {
        case .options: "kioskOptions"
        case .terms: "kioskTerms"
        case .branding: "kioskBranding"
        }
    }
    var verb: String { self == .options ? "appliedTo" : "sentTo" }
}
