import SwiftUI

struct VoucherRow: View {
    @Environment(AppModel.self) private var app
    let voucher: Voucher

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text(voucher.code).monospaced().fontWeight(.semibold).textSelection(.enabled)
                    Text(voucher.discount).foregroundStyle(.secondary)
                }
                Hint(voucher.details)
            }
            Spacer()
            Button(tr("vouchers.copyAria", ["code": voucher.code]), systemImage: "doc.on.doc") {
                app.copy(voucher.code, tr("vouchers.copySuccess", ["code": voucher.code]))
            }
            .labelStyle(.iconOnly).buttonStyle(.borderless).help(tr("vouchers.copyAria", ["code": voucher.code]))
            Button(tr("vouchers.delete"), systemImage: "trash", role: .destructive, action: remove)
                .labelStyle(.iconOnly).buttonStyle(.borderless).help(tr("vouchers.delete"))
            ActionToggle(label: tr("vouchers.toggleAria", ["code": voucher.code]), isOn: voucher.active, action: toggle).labelsHidden().disabled(app.busy)
        }
        .padding(.vertical, 4)
    }

    private func toggle(_ on: Bool) {
        app.mutate("PATCH", "/api/tenant/vouchers/\(voucher.id)", ["isActive": .bool(on)], tr(on ? "vouchers.activated" : "vouchers.deactivated", ["code": voucher.code]))
    }

    private func remove() {
        app.confirm("\(tr("vouchers.delete")) \(voucher.code)?", tr("mobile.deleteVoucher"), action: tr("vouchers.delete"), destructive: true) { [app, voucher] in
            app.mutate("DELETE", "/api/tenant/vouchers/\(voucher.id)", nil, tr("vouchers.deleteSuccess", ["code": voucher.code]))
        }
    }
}
