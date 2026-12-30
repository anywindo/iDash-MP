import SwiftUI

struct PaymentForm: View {
    @Environment(AppModel.self) private var app
    let config: PaymentConfig
    @State private var environment: String
    @State private var merchant: String
    @State private var enabled: Bool
    @State private var serverKey = ""
    @State private var password = ""

    init(config: PaymentConfig) {
        self.config = config
        _environment = State(initialValue: config.environment)
        _merchant = State(initialValue: config.merchantId)
        _enabled = State(initialValue: config.isEnabled)
    }

    var body: some View {
        let webhook = "\(app.config.webUrl)/api/webhooks/midtrans"
        Form {
            if !app.account.isOwner { Label(tr("settingsForms.ownerOnly"), systemImage: "lock").foregroundStyle(.orange) }
            Section {
                OptionPicker(tr("settingsForms.midtransEnv"), $environment, ["sandbox": tr("settingsForms.sandbox"), "production": tr("settingsForms.production")], segmented: true)
                TextRow(label: tr("settingsForms.merchantId"), text: $merchant, hint: tr("settingsForms.optional"))
                SecureRow(label: tr("settingsForms.serverKey"), text: $serverKey,
                          hint: config.serverKeyHint.map { tr("settingsForms.serverKeySaved", ["hint": $0]) } ?? tr("settingsForms.serverKeyHint"))
                Toggle(isOn: $enabled) { Labeled(tr("settingsForms.enablePayment"), tr("settingsForms.enablePaymentDesc")) }
            } footer: {
                Hint(tr("settingsForms.midtransFooter"))
            }
            .disabled(!app.account.isOwner)
            if app.account.isOwner {
                Section {
                    SecureRow(label: tr("settingsForms.confirmPassword"), text: $password, hint: tr("settingsForms.confirmPasswordDesc"))
                }
                HStack {
                    Button(tr("settingsForms.testConnection"), action: test).disabled(app.busy)
                    Spacer()
                    SaveButton(title: tr("settingsForms.saveMidtrans"), enabled: !password.isEmpty, action: save)
                }
            }
            Section {
                LabeledContent {
                    Button(tr("settingsForms.copyUrl"), systemImage: "doc.on.doc") { app.copy(webhook, tr("settingsForms.webhookCopied")) }
                } label: {
                    Labeled(tr("settingsForms.paymentNotificationUrl"), webhook)
                }
            } header: { Text(tr("settingsForms.webhookTitle")) } footer: { Hint(tr("settingsForms.webhookFooter")) }
        }
        .formStyle(.grouped)
    }

    private func test() {
        let body: JSONObject = ["environment": .string(environment), "serverKey": .string(serverKey.trimmed)]
        app.run { [app] in
            let res = try await app.api("POST", "/api/tenant/payment-config/test", body)
            return res.str("message").orNil ?? tr("settingsForms.midtransValid")
        }
    }

    private func save() {
        app.mutate("POST", "/api/tenant/payment-config", [
            "environment": .string(environment), "merchantId": .string(merchant.trimmed), "serverKey": .string(serverKey.trimmed),
            "isEnabled": .bool(enabled), "password": .string(password),
        ], tr("settingsForms.midtransSaved")) { password = ""; serverKey = "" }
    }
}
