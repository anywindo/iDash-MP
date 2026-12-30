import SwiftUI

struct LoginFields: View {
    @Bindable var model: AuthModel

    var body: some View {
        if model.mode == .register {
            AuthField(label: tr("login.businessName")) {
                TextField(tr("login.businessName"), text: $model.business, prompt: Text(tr("login.businessNamePlaceholder")))
                    .onChange(of: model.business) { model.business = model.business.limit(80) }
            }
        }
        AuthField(label: tr("common.email")) {
            TextField(tr("common.email"), text: $model.email, prompt: Text(tr("login.emailPlaceholder"))).textContentType(.username)
        }
        switch model.mode {
        case .recover:
            AuthField(label: tr("mobile.recoveryLink"), hint: tr("mobile.recoveryHint")) {
                TextField(tr("mobile.recoveryLink"), text: $model.recovery)
            }
            PasswordField(label: tr("reset.newPassword"), text: $model.password, reveal: $model.reveal, hint: tr("reset.passwordPlaceholder"), kind: .newPassword)
            PasswordField(label: tr("reset.confirmPassword"), text: $model.confirm, reveal: $model.reveal, kind: .newPassword)
        case .login, .register:
            PasswordField(label: tr("common.password"), text: $model.password, reveal: $model.reveal,
                          hint: model.mode == .register ? tr("login.passwordHint") : nil,
                          kind: model.mode == .register ? .newPassword : .password)
            Toggle(tr("login.rememberEmail"), isOn: $model.remember).toggleStyle(.checkbox)
        case .forgot:
            EmptyView()
        }
    }
}
