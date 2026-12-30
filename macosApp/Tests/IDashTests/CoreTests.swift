import CoreGraphics
import Foundation
import Testing
@testable import IDash

struct CoreTests {
    @Test func jsonRoundTrip() throws {
        let object: JSONObject = ["a": 1, "b": true, "c": "x", "d": .null, "e": ["f": [1, 2]]]
        let decoded = try JSONDecoder().decode(JSONObject.self, from: Data(object.encoded.utf8))
        #expect(decoded == object)
        #expect(decoded.bool("b") && decoded.int("a") == 1 && decoded.str("d", "-") == "-")
    }

    @Test func wibFormatting() throws {
        let date = try Date("2026-12-29T18:30:00Z", strategy: .iso8601)
        #expect(date.wibDay == "2026-12-30")
        #expect(date.wibTime == "01:30")
        #expect(Date.wibTime("09:05").wibTime == "09:05")
    }

    @Test func colors() {
        #expect(RGBA.parse("#6366f1").hex == "#6366f1")
        #expect(abs(RGBA.parse("rgba(0,0,0,0.35)").a - 0.35) < 0.01)
    }

    @Test func assetsLoad() async throws {
        _ = try await ImageStore.shared.image(EditorAssets.placeholder)
        #expect(await !LegalDocument.all("en").isEmpty)
        #expect(await !LegalDocument.all("id").isEmpty)
    }

    @Test func compressionFitsBudget() throws {
        let data = try #require(Assets.data("media/mainsite_bg.jpg"))
        let image = try #require(Bitmap.decode(data, maxDim: 1000))
        let (url, _) = Bitmap.compressed(image, maxBytes: 60_000)
        #expect(url.hasPrefix("data:image/jpeg"))
        #expect(try #require(Bitmap.decode(dataURL: url)).count <= 60_000)
    }

    func snapshot(_ layers: [JSONObject]) -> EditorSnapshot {
        EditorSnapshot(id: nil, name: "", description: "", presetId: "", dpi: 300, width: 100, height: 200, background: "#000000", frame: "",
                       layers: layers.map(Layer.init), tags: "", theme: "", colorStyle: "", isActive: true, syncMode: "all", targets: [],
                       selection: [], canUndo: false, canRedo: false, dirty: false, canPaste: false, guides: [], snapGuides: [],
                       fits: 0, slotCount: 0, needsBake: true, devices: [])
    }

    @Test func renderIsTopDownAndBakePunchesSlots() throws {
        let doc = snapshot([
            ["id": "r", "type": "rect", "x": 0, "y": 0, "width": 100, "height": 20, "fill": "#ff0000"],
            ["id": "s", "type": "slot", "x": 20, "y": 100, "width": 60, "height": 60],
        ])
        let image = try #require(Renderer(assets: EditorAssets()).render(doc, bake: true))
        let px = Bitmap.rgba(image, 100, 200)
        func at(_ x: Int, _ y: Int) -> [UInt8] { Array(px[(y * 100 + x) * 4..<(y * 100 + x) * 4 + 4]) }
        #expect(at(50, 10) == [255, 0, 0, 255])
        #expect(at(50, 50) == [0, 0, 0, 255])
        #expect(at(50, 130)[3] == 0)
    }
}
