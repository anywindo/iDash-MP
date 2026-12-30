import SwiftUI

struct DestinationView: View {
    @Environment(AppModel.self) private var app
    let destination: Destination

    var body: some View {
        switch destination {
        case .overview: OverviewScreen()
        case .devices: DevicesScreen()
        case .transactions: TransactionsScreen()
        case .outputs: OutputsScreen()
        case .kiosk: KioskScreen(page: .options)
        case .terms: KioskScreen(page: .terms)
        case .branding: KioskScreen(page: .branding)
        case .templates: TemplatesScreen()
        case .merchant: MerchantScreen(tenant: app.tenant)
        case .payment: PaymentScreen()
        case .vouchers: VouchersScreen()
        case .alerts: AlertsScreen(tenant: app.tenant)
        case .team: TeamScreen()
        case .logs: LogsScreen()
        case .legal: LegalScreen()
        }
    }
}
