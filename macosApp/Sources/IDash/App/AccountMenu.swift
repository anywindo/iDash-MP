import SwiftUI

struct AccountMenu: View {
    @Environment(AppModel.self) private var app

    var body: some View {
        Menu {
            if app.account.memberships.count > 1 {
                Section(tr("nav.selectTenant")) {
                    ForEach(app.account.memberships) { member in
                        Button {
                            app.switchTenant(member.id)
                        } label: {
                            if member.id == app.tenant.id { Label(member.name, systemImage: "checkmark") } else { Text(member.name) }
                            Text(tr("team.role", ["role": member.role]))
                        }
                    }
                }
            }
            Section(app.account.email) {
                SettingsLink { Text("\(tr("mobile.preferences"))…") }
                Button(tr("common.logout"), action: app.confirmSignOut)
            }
        } label: {
            HStack(spacing: 10) {
                BrandImage(name: "app_mark").frame(width: 30, height: 30).clipShape(.rect(cornerRadius: 7))
                VStack(alignment: .leading) {
                    Text(app.tenant.name).fontWeight(.semibold)
                    Text(app.account.email).font(.caption).foregroundStyle(.secondary)
                }
                .lineLimit(1)
                Spacer(minLength: 0)
                Image(systemName: "chevron.up.chevron.down").font(.caption).foregroundStyle(.secondary)
            }
            .padding(8)
            .contentShape(.rect)
        }
        .menuStyle(.button)
        .buttonStyle(.plain)
        .menuIndicator(.hidden)
        .padding(.horizontal, 6)
    }
}
