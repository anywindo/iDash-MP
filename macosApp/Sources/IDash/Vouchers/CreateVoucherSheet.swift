import IDashCore
import SwiftUI

struct CreateVoucherSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let devices: [Option]
    @State private var code: String
    @State private var type = "free"
    @State private var value = ""
    @State private var quota = "1"
    @State private var device = ""
    @State private var expiry: Date?

    init(devices: [Option], code: String) {
        self.devices = devices
        _code = State(initialValue: code)
    }

    private var valid: Bool {
        code.wholeMatch(of: /[A-Z0-9_\-]{6,32}/) != nil && (Int(quota) ?? 0) > 0 && (type == "free" || Int(value) != nil)
    }

    var body: some View {
        FormSheet(title: tr("vouchers.createTitle"), confirm: tr("vouchers.create"), enabled: valid, height: 600, action: create) {
            Section {
                HStack {
                    TextRow(label: tr("vouchers.codeLabel"), text: $code).monospaced()
                        .onChange(of: code) {
                            let clean = String(code.uppercased().filter { $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }.prefix(32))
                            if clean != code { code = clean }
                        }
                    Button(tr("vouchers.random")) { code = app.core.voucherCode() }
                }
            } footer: { Hint(tr("vouchers.codeDesc")) }
            Section {
                OptionPicker(tr("vouchers.discountType"), $type, ["free": tr("vouchers.free"), "fixed": tr("vouchers.fixed"), "percent": tr("vouchers.percent")], segmented: true)
                    .onChange(of: type) { value = "" }
                if type == "fixed" { DigitsField(label: tr("vouchers.fixedLabel"), text: $value, hint: tr("vouchers.fixedDesc"), unit: "Rp") }
                if type == "percent" { DigitsField(label: tr("vouchers.percentLabel"), text: $value, hint: tr("vouchers.percentDesc"), unit: "%") }
                DigitsField(label: tr("vouchers.quota"), text: $quota, hint: tr("vouchers.quotaDesc"))
            }
            Section {
                OptionPicker(tr("vouchers.targetDevice"), $device, [Option(id: "", label: tr("vouchers.allMachines"))] + devices)
                LabeledContent {
                    OptionalDatePicker(label: tr("vouchers.expiresAria"), date: $expiry)
                } label: {
                    Labeled(tr("vouchers.expires"), tr("vouchers.expiresDesc"))
                }
            }
        }
    }

    private func create() {
        let body: JSONObject = [
            "code": .string(code), "discountType": .string(type), "discountValue": JSONValue(type == "free" ? 0 : Int(value)),
            "maxUses": JSONValue(Int(quota)), "deviceId": JSONValue(device.orNil), "expiresAt": JSONValue(expiry.map { "\($0.wibDay)T23:59:59+07:00" }),
        ]
        app.mutate("POST", "/api/tenant/vouchers", body, tr("vouchers.createSuccess", ["code": code])) { dismiss() }
    }
}
