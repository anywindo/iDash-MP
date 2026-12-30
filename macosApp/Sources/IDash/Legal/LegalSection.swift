import Foundation

nonisolated struct LegalSection: Decodable, Identifiable {
    let heading: String
    let paragraphs: [String]?
    let bullets: [String]?
    var id: String { heading }
}
