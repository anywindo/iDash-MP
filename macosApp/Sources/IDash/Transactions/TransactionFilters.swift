import SwiftUI

struct TransactionFilters: View {
    let list: PaymentList
    @Binding var query: PaymentQuery

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            FilterBar {
                OptionPicker(tr("transactions.colStatus"), $query.status,
                             [Option(id: "all", label: "\(tr("transactions.statusAll")) (\(list.total))")] + list.statuses)
                OptionPicker(tr("transactions.filterTypeAria"), $query.type, [
                    "all": tr("transactions.allTypes"), "session": tr("transactions.sessionPhoto"), "reprint": tr("transactions.reprint"),
                ])
                OptionPicker(tr("transactions.filterDeviceAria"), $query.device, [
                    Option(id: "all", label: tr("transactions.allDevices")), Option(id: "unbound", label: tr("transactions.unboundDevice")),
                ] + list.devices)
                .frame(maxWidth: 220)
                OptionPicker(tr("transactions.dateRangeAria"), $query.range, [
                    "all": tr("transactions.dateAll"), "today": tr("transactions.dateToday"), "7d": tr("transactions.date7d"),
                    "30d": tr("transactions.date30d"), "custom": tr("transactions.dateCustom"),
                ])
                Spacer(minLength: 0)
            }
            .labelsHidden()
            if query.range == "custom" {
                FilterBar {
                    OptionalDatePicker(label: tr("transactions.fromDateAria"), date: $query.from)
                    Text(tr("transactions.dateTo")).foregroundStyle(.secondary)
                    OptionalDatePicker(label: tr("transactions.toDateAria"), date: $query.to)
                    Spacer()
                }
                .padding(.top, -6)
            }
        }
    }
}
