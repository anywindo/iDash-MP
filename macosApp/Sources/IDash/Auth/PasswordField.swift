import SwiftUI

struct PasswordField: View {
    let label: String
    @Binding var text: String
    @Binding var reveal: Bool
    var hint: String?
    var kind = NSTextContentType.password

    var body: some View {
        AuthField(label: label, hint: hint) {
            HStack {
                Group {
                    if reveal { TextField(label, text: $text) } else { SecureField(label, text: $text) }
                }
                .textContentType(kind)
                Button(tr(reveal ? "login.hidePassword" : "login.showPassword"), systemImage: reveal ? "eye.slash" : "eye") { reveal.toggle() }
                    .labelStyle(.iconOnly)
                    .buttonStyle(.borderless)
            }
        }
    }
}
