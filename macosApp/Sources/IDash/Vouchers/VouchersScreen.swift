import IDashCore
import SwiftUI

struct VouchersScreen: View {
    @Environment(AppModel.self) private var app
    @State private var creating = false

    var body: some View {
        Loadable(method: "vouchers") { (list: VoucherList) in
            Group {
                if list.vouchers.isEmpty {
                    EmptyMessage(title: tr("vouchers.emptyTitle"), symbol: "ticket")
                } else {
                    Form {
                        Section {
                            ForEach(list.vouchers) { VoucherRow(voucher: $0) }
                        } header: { Text(tr("vouchers.listTitle")) } footer: { Hint(tr("vouchers.listFooter")) }
                    }
                    .formStyle(.grouped)
                }
            }
            .sheet(isPresented: $creating) { CreateVoucherSheet(devices: list.devices, code: app.core.voucherCode()) }
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button(tr("vouchers.createTitle"), systemImage: "plus") { creating = true }.help(tr("vouchers.createTitle"))
                }
            }
        }
    }
}
