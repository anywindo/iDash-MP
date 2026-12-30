import Foundation

nonisolated struct LegalDocument: Decodable, Identifiable {
    let slug: String
    let title: String
    let description: String
    let sections: [LegalSection]
    var id: String { slug }

    @MainActor private static var cache: [String: [String: LegalDocument]] = [:]

    @MainActor static func all(_ language: String) -> [String: LegalDocument] {
        if let hit = cache[language] { return hit }
        let docs = Assets.data("legal/\(language).json").flatMap { try? JSONDecoder().decode([String: LegalDocument].self, from: $0) } ?? [:]
        cache[language] = docs
        return docs
    }
}
