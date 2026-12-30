import SwiftUI

struct LayerNumber: View {
    @Environment(EditorModel.self) private var model
    let id: String, key: String, field: String
    let range: ClosedRange<Double>
    let fallback: Double
    let decimals: Int

    init(_ id: String, _ key: String, _ field: String, _ range: ClosedRange<Double> = -100_000...100_000, _ fallback: Double = 0, decimals: Int = 0) {
        self.id = id; self.key = key; self.field = field; self.range = range; self.fallback = fallback; self.decimals = decimals
    }

    var body: some View {
        @Bindable var model = model
        NumberRow(key.count == 1 ? key : tr("editor.inspector.\(key)"), $model[id, number: field, fallback: fallback], range, decimals: decimals)
    }
}
