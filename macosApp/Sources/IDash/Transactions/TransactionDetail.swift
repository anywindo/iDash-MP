import SwiftUI

struct TransactionDetail: View {
    @Environment(AppModel.self) private var app
    let payment: Payment
    @State private var webhook: String?

    var body: some View {
        Form {
            Section(tr("transactions.detailTitle")) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(payment.amount).font(.title.bold()).monospacedDigit()
                    Pill(payment.badge)
                }
                if payment.status == "pending" {
                    SaveButton(title: tr("transactions.checkStatusMidtrans"), action: sync)
                }
            }
            Section {
                LabeledContent(tr("transactions.colOrderId"), value: payment.orderId)
                LabeledContent(tr("transactions.colType"), value: payment.typeDetail)
                LabeledContent(tr("transactions.colDevice"), value: payment.device)
                LabeledContent(tr("transactions.providerTxId"), value: payment.providerId)
                LabeledContent(tr("transactions.colCreated"), value: payment.created)
                LabeledContent(tr("transactions.colPaid"), value: payment.paid)
                LabeledContent(tr("transactions.colExpires"), value: payment.expires)
            }
            .textSelection(.enabled)
            if let webhook {
                Section(tr("transactions.webhookPayload")) {
                    Text(webhook).font(.caption.monospaced()).textSelection(.enabled)
                }
            }
        }
        .formStyle(.grouped)
        .task(id: payment.status) {
            let value: String?? = try? await app.load("webhook", ["id": .string(payment.id)])
            webhook = value ?? nil
        }
    }

    private func sync() {
        app.request("syncTransaction", ["id": .string(payment.id), "status": .string(payment.status), "orderId": .string(payment.orderId)])
    }
}
