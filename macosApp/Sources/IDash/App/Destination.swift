import Foundation

enum Destination: String, CaseIterable, Identifiable, Hashable {
    case overview, devices, transactions, outputs
    case kiosk, terms, branding, templates
    case merchant, payment, vouchers
    case alerts, team, logs, legal

    var id: Self { self }

    static let groups: [(String, [Destination])] = [
        ("nav.groups.operational", [.overview, .devices, .transactions, .outputs]),
        ("nav.groups.kiosk", [.kiosk, .terms, .branding, .templates]),
        ("nav.groups.commerce", [.merchant, .payment, .vouchers]),
        ("nav.groups.system", [.alerts, .team, .logs]),
    ]

    var titleKey: String { self == .legal ? "common.legalDocs" : "nav.items.\(rawValue)" }

    var symbol: String {
        switch self {
        case .overview: "square.grid.2x2"
        case .devices: "desktopcomputer"
        case .transactions: "receipt"
        case .outputs: "photo.on.rectangle"
        case .kiosk: "hand.tap"
        case .terms: "doc.text"
        case .branding: "paintpalette"
        case .templates: "rectangle.3.group"
        case .merchant: "storefront"
        case .payment: "creditcard"
        case .vouchers: "ticket"
        case .alerts: "bell"
        case .team: "person.2"
        case .logs: "clock.arrow.circlepath"
        case .legal: "building.columns"
        }
    }
}
