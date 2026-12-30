import SwiftUI

struct SecureRow: View {
    let label: String
    @Binding var text: String
    var hint: String?

    var body: some View {
        SecureField(text: $text, prompt: Text("")) { Labeled(label, hint) }
    }
}
