import SwiftUI

struct TransactionsTable: View {
    @Environment(AppModel.self) private var app
    let list: PaymentList
    @State private var query = PaymentQuery()
    @State private var result: PaymentFilter?
    @State private var rows: [Payment] = []
    @State private var order = [KeyPathComparator(\Payment.createdValue, order: .reverse)]
    @State private var selection: String?
    @State private var inspecting = false

    var body: some View {
        VStack(spacing: 0) {
            TransactionFilters(list: list, query: $query)
            Divider()
            Table(rows, selection: $selection, sortOrder: $order) {
                TableColumn(tr("transactions.colOrderId"), value: \.orderId) { Text($0.orderId).monospaced() }
                TableColumn(tr("transactions.colType"), value: \.type)
                TableColumn(tr("transactions.colDevice"), value: \.device)
                TableColumn(tr("transactions.colAmount"), value: \.amountValue) { Text($0.amount).monospacedDigit() }
                TableColumn(tr("transactions.colStatus"), value: \.stateLabel) { Pill($0.badge) }
                TableColumn(tr("transactions.colCreated"), value: \.createdValue) { Text($0.created) }.width(min: 150, ideal: 170)
            }
            .contextMenu(forSelectionType: String.self) { ids in
                if let row = rows.first(where: { ids.contains($0.id) }) {
                    Button(tr("transactions.detail")) { selection = row.id; inspecting = true }
                }
            } primaryAction: { _ in inspecting = true }
            .overlay { if result != nil && rows.isEmpty { EmptyMessage(title: tr("transactions.empty"), symbol: "receipt") } }
            Divider()
            HStack {
                Text(result?.summary ?? "").foregroundStyle(.secondary)
                Spacer()
            }
            .padding(.horizontal, 20).padding(.vertical, 8)
        }
        .searchable(text: $query.text, prompt: tr("transactions.searchPlaceholder"))
        .task(id: query) { await filter() }
        .onChange(of: list) { Task { await filter() } }
        .onChange(of: order) { rows.sort(using: order) }
        .onChange(of: selection) { if selection != nil { inspecting = true } }
        .inspector(isPresented: $inspecting) {
            Group {
                if let row = list.items.first(where: { $0.id == selection }) {
                    TransactionDetail(payment: row).id(row.id)
                } else {
                    EmptyMessage(title: tr("transactions.detailTitle"), symbol: "receipt")
                }
            }
            .inspectorColumnWidth(min: 280, ideal: 320, max: 440)
        }
        .toolbar {
            ToolbarItemGroup {
                Button(tr("transactions.exportCsv"), systemImage: "square.and.arrow.up", action: export)
                    .help(tr("transactions.exportCsv")).disabled(rows.isEmpty)
                Button(tr("transactions.detail"), systemImage: "sidebar.trailing") { inspecting.toggle() }
                    .help(tr("transactions.detail"))
            }
        }
    }

    private func filter() async {
        let asked = query
        guard let next: PaymentFilter = try? await app.load("filterTransactions", asked.args), asked == query else { return }
        let ids = Set(next.ids)
        rows = list.items.filter { ids.contains($0.id) }.sorted(using: order)
        result = next
    }

    private func export() {
        Task {
            do {
                let file: ExportFile = try await app.load("csv", query.args)
                if try await Desktop.save(Data(file.csv.utf8), name: file.name) { app.notify(tr("mobile.csvSaved")) }
            } catch {
                app.notify(error.localizedDescription, failed: true)
            }
        }
    }
}
