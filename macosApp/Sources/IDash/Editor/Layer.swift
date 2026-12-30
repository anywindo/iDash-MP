import Foundation

nonisolated struct Layer: Codable, Hashable, Identifiable, Sendable {
    var json: JSONObject
    var children: [Layer]

    static let tools = ["slot", "rect", "ellipse", "star", "polygon", "line", "arrow", "text", "image"]

    init(_ json: JSONObject) {
        self.json = json
        children = json.objs("children").map(Layer.init)
    }
    init(from decoder: any Decoder) throws { self.init(try JSONObject(from: decoder)) }
    func encode(to encoder: any Encoder) throws { try json.encode(to: encoder) }

    var id: String { str("id") }
    var type: String { str("type", "slot") }
    var name: String { str("name") }
    var x: Double { num("x") }
    var y: Double { num("y") }
    var w: Double { num("width", 100) }
    var h: Double { num("height", 100) }
    var rotation: Double { num("rotation") }
    var opacity: Double { num("opacity", 1) }
    var visible: Bool { bool("visible", true) }
    var locked: Bool { bool("locked") }
    var family: String {
        str("fontFamily", "Inter").split(separator: ",").first.map { String($0).trimmingCharacters(in: CharacterSet(charactersIn: " \"'")) }?.orNil ?? "Inter"
    }
    var weight: Int {
        let raw = str("fontWeight", "700")
        return Int(raw) ?? (raw == "normal" ? 400 : 700)
    }
    var fontKey: String { "\(family)|\(weight)" }
    var flattened: [Layer] { [self] + children.flatMap(\.flattened) }

    var symbol: String { Layer.symbol(type) }
    static func symbol(_ type: String) -> String {
        switch type {
        case "slot": "person.crop.rectangle"
        case "rect": "rectangle"
        case "ellipse": "circle"
        case "star": "star"
        case "polygon": "hexagon"
        case "line": "minus"
        case "arrow": "arrow.right"
        case "text": "textformat"
        case "image": "photo"
        case "group": "folder"
        default: "square.dashed"
        }
    }

    func str(_ k: String, _ d: String = "") -> String { json.str(k, d) }
    func num(_ k: String, _ d: Double = 0) -> Double { json.num(k, d) }
    func bool(_ k: String, _ d: Bool = false) -> Bool { json.bool(k, d) }
    func positive(_ k: String, _ d: Double) -> Double { let v = num(k); return v > 0 ? v : d }
}
