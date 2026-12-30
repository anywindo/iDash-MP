import SwiftUI

struct MerchantScreen: View {
    @Environment(AppModel.self) private var app
    @State private var name: String
    @State private var price: String
    @State private var reprint: String
    @State private var timeout: String

    init(tenant: Tenant) {
        _name = State(initialValue: tenant.name)
        _price = State(initialValue: "\(tenant.price)")
        _reprint = State(initialValue: tenant.reprintPrice.map(String.init) ?? "")
        _timeout = State(initialValue: "\(tenant.expiry)")
    }

    var body: some View {
        Form {
            Section {
                TextRow(label: tr("settingsForms.merchantName"), text: $name, limit: 80)
                DigitsField(label: tr("settingsForms.sessionPrice"), text: $price, hint: tr("settingsForms.sessionPriceDesc"), unit: "Rp")
                DigitsField(label: tr("settingsForms.reprintPrice"), text: $reprint, hint: tr("settingsForms.reprintPriceDesc"), unit: "Rp")
                DigitsField(label: tr("settingsForms.paymentTimeout"), text: $timeout, hint: tr("settingsForms.paymentTimeoutDesc"), unit: tr("settingsForms.secondsUnit"))
            } footer: {
                Hint(tr("settingsForms.merchantFooter"))
            }
            HStack {
                Spacer()
                SaveButton(title: tr("settingsForms.saveMerchant"), enabled: !name.isBlank && Int(price) != nil && Int(timeout) != nil, action: save)
            }
        }
        .formStyle(.grouped)
        .navigationSubtitle(tr("pages.merchantSubtitle"))
    }

    private func save() {
        app.saveTenant(["merchantName": .string(name.trimmed), "defaultPriceIdr": JSONValue(Int(price)),
                        "reprintPriceIdr": JSONValue(Int(reprint)), "qrisExpirySeconds": JSONValue(Int(timeout))], tr("settingsForms.merchantSaved"))
    }
}
