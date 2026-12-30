import Foundation

struct Toast: Equatable, Identifiable {
    let id = UUID()
    let text: String
    let failed: Bool
}
