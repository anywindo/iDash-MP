import SwiftUI

struct TransactionsScreen: View {
    var body: some View {
        Loadable(method: "transactions", poll: 30, live: ["transactions"]) { (list: PaymentList) in
            TransactionsTable(list: list)
        }
    }
}
