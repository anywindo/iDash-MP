import SwiftUI

struct OverviewContent: View {
    @Environment(AppModel.self) private var app
    let data: Overview
    private let cards: [(String, Destination)] = [("banknote", .transactions), ("desktopcomputer", .devices), ("receipt", .transactions), ("printer", .devices)]

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 200), spacing: 16)], spacing: 16) {
                    ForEach(Array(data.stats.enumerated()), id: \.element.id) { index, stat in
                        StatCard(stat: stat, symbol: cards[index].0) { app.destination = cards[index].1 }
                    }
                }
                RevenueChart(data: data)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 340), spacing: 16, alignment: .top)], alignment: .leading, spacing: 16) {
                    AlertsCard(alerts: data.alerts)
                    Card(title: tr("overview.recentTx"), action: tr("overview.viewAll"), perform: { app.destination = .transactions }) {
                        if data.recent.isEmpty { InfoRow(tr("overview.noTx"), tr("overview.noTxDesc"), symbol: "receipt") }
                        ForEach(data.recent) { tx in
                            InfoRow(tx.orderId, "\(tx.device) · \(tx.type) · \(tx.time)") {
                                VStack(alignment: .trailing, spacing: 3) {
                                    Text(tx.amount).fontWeight(.semibold).monospacedDigit()
                                    Pill(tx.badge)
                                }
                            }
                        }
                    }
                    Card(title: tr("overview.deviceStatus"), action: tr("overview.manageAll"), perform: { app.destination = .devices }) {
                        if data.devices.isEmpty { InfoRow(tr("overview.noKiosk"), tr("overview.noKioskDesc"), symbol: "desktopcomputer") }
                        ForEach(data.devices) { device in
                            Button { app.open(device: device.id) } label: {
                                HStack(spacing: 10) {
                                    Dot(online: device.online)
                                    InfoRow(device.name, device.summary) {
                                        Pill(tr(device.online ? "overview.online" : "overview.offline"), device.online ? .ok : .neutral)
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    if !data.perDevice.isEmpty {
                        Card(title: tr("analytics.perDevice"), footer: tr("analytics.perDeviceDesc")) {
                            ForEach(data.perDevice) { row in
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack { Text(row.name); Spacer(); Text(row.total).fontWeight(.semibold).monospacedDigit() }
                                    ProgressView(value: row.share)
                                    Text(row.count).font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                    Card(title: tr("overview.activeVouchers"), action: tr("overview.manage"), perform: { app.destination = .vouchers }, footer: data.voucherFooter) {
                        if data.vouchers.isEmpty { InfoRow(tr("overview.noVoucher"), tr("overview.noVoucherDesc"), symbol: "ticket") }
                        ForEach(data.vouchers) { voucher in
                            InfoRow(voucher.code, voucher.discount, symbol: "ticket", tone: .accent) {
                                Text(voucher.usage).font(.callout).foregroundStyle(.secondary)
                            }
                        }
                    }
                    Card(title: tr("overview.recentCommands"), action: tr("overview.openLogs"), perform: { app.destination = .logs }) {
                        if data.commands.isEmpty { InfoRow(tr("overview.noCommands"), tr("overview.noCommandsDesc"), symbol: "terminal") }
                        ForEach(data.commands) { CommandRow(command: $0, cancellable: false) }
                    }
                }
            }
            .padding(20)
        }
    }
}
