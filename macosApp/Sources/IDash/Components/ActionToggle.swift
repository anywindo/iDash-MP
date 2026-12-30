import SwiftUI

/// A toggle that reflects server state and sends a request when flipped.
struct ActionToggle: View {
    let label: String
    var hint: String?
    let isOn: Bool
    let action: (Bool) -> Void

    var body: some View {
        Toggle(isOn: Binding(get: { isOn }, set: { next in if next != isOn { action(next) } })) { Labeled(label, hint) }
            .toggleStyle(.switch)
    }
}
