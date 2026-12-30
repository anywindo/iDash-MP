import SwiftUI

extension Tone {
    var color: Color {
        switch self {
        case .neutral: .secondary
        case .ok: .green
        case .warn: .orange
        case .err: .red
        case .accent: .brand
        }
    }
}

extension Color {
    static let brand = Color(.sRGB, red: 0.45, green: 0.22, blue: 1.0)
}
