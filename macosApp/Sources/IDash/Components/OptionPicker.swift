import SwiftUI

struct OptionPicker: View {
    let label: String
    @Binding var selection: String
    let options: [Option]
    var segmented = false

    init(_ label: String, _ selection: Binding<String>, _ options: [Option], segmented: Bool = false) {
        self.label = label; _selection = selection; self.options = options; self.segmented = segmented
    }

    init(_ label: String, _ selection: Binding<String>, _ options: KeyValuePairs<String, String>, segmented: Bool = false) {
        self.init(label, selection, options.map { Option(id: $0.key, label: $0.value) }, segmented: segmented)
    }

    var body: some View {
        let picker = Picker(label, selection: $selection) {
            if !options.contains(where: { $0.id == selection }) { Text(selection).tag(selection) }
            ForEach(options) { Text($0.label).tag($0.id) }
        }
        if segmented { picker.pickerStyle(.segmented) } else { picker.pickerStyle(.menu) }
    }
}
