import SwiftUI

struct PaymentScreen: View {
    var body: some View {
        Loadable(method: "payment") { (config: PaymentConfig) in
            PaymentForm(config: config).id(config)
        }
        .navigationSubtitle(tr("pages.paymentSubtitle"))
    }
}
