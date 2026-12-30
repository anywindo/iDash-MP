import SwiftUI

struct LayoutPanel: View {
    @Environment(EditorModel.self) private var model
    @State private var margin = 48.0
    @State private var gap = 24.0
    @State private var rounded: Bool
    @State private var radius: Double

    init(radius initial: Double?) {
        _rounded = State(initialValue: initial != nil)
        _radius = State(initialValue: initial ?? 16)
    }

    var body: some View {
        let slots = model.doc.layers.count { $0.type == "slot" }
        Form {
            PanelSection(title: tr("editor.inspector.layoutTitle"), note: tr("editor.inspector.layoutNote")) {
                FlowLayout {
                    ForEach(model.app.config.layouts, id: \.self) { size in
                        Button { apply(size[0], size[1]) } label: { Text(verbatim: "\(size[0])×\(size[1])") }
                    }
                }
                NumberRow(tr("editor.inspector.margin"), $margin, 0...2000)
                NumberRow(tr("editor.inspector.gap"), $gap, 0...200)
            }
            Section {
                FlowLayout {
                    Button(tr("editor.inspector.spaceV")) { model.perform("distribute", ["horizontal": false]) }.disabled(slots < 3)
                    Button(tr("editor.inspector.spaceH")) { model.perform("distribute", ["horizontal": true]) }.disabled(slots < 3)
                    Button(tr("editor.inspector.sameSize")) { model.perform("matchSizes") }.disabled(slots < 2)
                }
                Toggle(tr("editor.inspector.rounded"), isOn: $rounded)
                if rounded {
                    VStack(alignment: .leading) {
                        LabeledContent(tr("editor.inspector.cornerRadiusPx")) { Text(Int(radius), format: .number).monospacedDigit() }
                        Slider(value: $radius, in: 0...160, step: 1) { Text(tr("editor.inspector.cornerRadiusPx")) }.labelsHidden()
                    }
                }
            }
        }
        .formStyle(.grouped)
        .onChange(of: rounded) {
            if radius <= 0 { radius = 16 }
            setRadius(rounded ? radius : 0)
        }
        .onChange(of: radius) { if rounded { setRadius(radius) } }
    }

    private func apply(_ cols: Int, _ rows: Int) {
        model.perform("layout", ["cols": JSONValue(cols), "rows": JSONValue(rows), "margin": JSONValue(Int(margin)),
                                 "gap": JSONValue(Int(gap)), "radius": JSONValue(rounded ? Int(radius) : 0)])
    }

    private func setRadius(_ value: Double) { model.perform("radiusAll", ["radius": JSONValue(Int(value))]) }
}
