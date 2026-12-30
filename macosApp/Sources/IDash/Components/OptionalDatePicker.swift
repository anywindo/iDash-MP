import SwiftUI

/// A WIB calendar day that can be left unset.
struct OptionalDatePicker: View {
    let label: String
    @Binding var date: Date?

    var body: some View {
        HStack(spacing: 6) {
            if let current = date {
                DatePicker(label, selection: Binding { current } set: { date = $0 }, displayedComponents: .date)
                    .labelsHidden()
                    .environment(\.timeZone, Date.wibZone)
                Button(tr("devices.reset"), systemImage: "xmark.circle.fill") { date = nil }
                    .labelStyle(.iconOnly).buttonStyle(.borderless).foregroundStyle(.secondary)
                    .help(tr("devices.reset"))
            } else {
                Button(label, systemImage: "calendar") { date = .now }
            }
        }
    }
}
