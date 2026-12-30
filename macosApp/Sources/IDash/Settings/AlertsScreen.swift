import SwiftUI

struct AlertsScreen: View {
    @Environment(AppModel.self) private var app
    @State private var enabled: Bool
    @State private var webhook: String
    @State private var chat: String
    @State private var threshold: String

    init(tenant: Tenant) {
        _enabled = State(initialValue: tenant.alerts)
        _webhook = State(initialValue: tenant.webhook)
        _chat = State(initialValue: tenant.chatId)
        _threshold = State(initialValue: "\(tenant.threshold)")
    }

    var body: some View {
        Form {
            Toggle(isOn: $enabled) { Labeled(tr("settingsForms.enableAlerts"), tr("settingsForms.enableAlertsDesc")) }
            Section {
                TextRow(label: tr("settingsForms.webhookUrl"), text: $webhook, hint: tr("settingsForms.webhookUrlDesc"))
                TextRow(label: tr("settingsForms.telegramChatId"), text: $chat, hint: tr("settingsForms.telegramChatIdDesc"))
                DigitsField(label: tr("settingsForms.lowPaper"), text: $threshold, hint: tr("settingsForms.lowPaperDesc"))
            } footer: {
                Hint(tr("settingsForms.alertsFooter"))
            }
            HStack {
                Spacer()
                Button(tr("settingsForms.testAlert"), action: test).disabled(app.busy || webhook.isBlank)
                SaveButton(title: tr("settingsForms.saveAlerts"), enabled: Int(threshold) != nil, action: save)
            }
        }
        .formStyle(.grouped)
        .navigationSubtitle(tr("pages.alertsSubtitle"))
    }

    private func test() {
        app.mutate("POST", "/api/tenant/alerts/test", ["alertWebhookUrl": .string(webhook.trimmed), "alertTelegramChatId": .string(chat.trimmed)], tr("settingsForms.alertTestSent"))
    }

    private func save() {
        let t = app.tenant
        app.saveTenant([
            "merchantName": .string(t.name), "defaultPriceIdr": JSONValue(t.price), "qrisExpirySeconds": JSONValue(t.expiry),
            "alertsEnabled": .bool(enabled), "alertWebhookUrl": JSONValue(webhook.orNil), "alertTelegramChatId": JSONValue(chat.orNil),
            "alertLowPaperThreshold": JSONValue(Int(threshold)),
        ], tr("settingsForms.alertsSaved"))
    }
}
