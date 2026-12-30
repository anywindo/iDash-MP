import SwiftUI

struct NumberRow: View {
    let label: String
    @Binding var value: Double
    var range: ClosedRange<Double> = -100_000...100_000
    var decimals = 0
    var hint: String?

    init(_ label: String, _ value: Binding<Double>, _ range: ClosedRange<Double> = -100_000...100_000, decimals: Int = 0, hint: String? = nil) {
        self.label = label
        self.range = range
        self.decimals = decimals
        self.hint = hint
        _value = value
    }

    var body: some View {
        LabeledContent {
            HStack(spacing: 4) {
                TextField(label, value: $value, format: .number.grouping(.never).precision(.fractionLength(0...decimals)))
                    .labelsHidden()
                    .textFieldStyle(.roundedBorder)
                    .multilineTextAlignment(.trailing)
                    .monospacedDigit()
                    .frame(maxWidth: 90)
                Stepper(label, value: $value, in: range, step: decimals > 0 ? 0.05 : 1).labelsHidden()
            }
        } label: {
            Labeled(label, hint)
        }
        .onChange(of: value) {
            if value < range.lowerBound { value = range.lowerBound }
            if value > range.upperBound { value = range.upperBound }
        }
    }
}
