import SwiftUI

struct TeamScreen: View {
    @Environment(AppModel.self) private var app
    @State private var email = ""
    @State private var role = "admin"

    var body: some View {
        let owner = app.account.isOwner
        Loadable(method: "team") { (members: [TeamMember]) in
            Form {
                Section {
                    ForEach(members) { member in
                        InfoRow(member.me ? "\(member.email) \(tr("team.you"))" : member.email, tr("team.role", ["role": member.role]), symbol: "person.crop.circle") {
                            if owner && !member.me { Button(tr("team.remove"), role: .destructive) { remove(member) } }
                        }
                    }
                } header: { Text(tr("team.title")) } footer: { Hint(tr(owner ? "team.ownerFooter" : "team.adminFooter")) }
                if owner {
                    Section(tr("team.addMember")) {
                        TextRow(label: tr("common.email"), text: $email)
                        OptionPicker(tr("team.role", ["role": ""]).trimmingCharacters(in: .punctuationCharacters.union(.whitespaces)), $role,
                                     ["admin": tr("team.admin"), "owner": tr("team.owner")], segmented: true)
                        HStack {
                            Spacer()
                            SaveButton(title: tr("team.addMember"), enabled: email.contains("@"), action: add)
                        }
                    }
                }
            }
            .formStyle(.grouped)
        }
        .navigationSubtitle(tr("pages.teamSubtitle"))
    }

    private func add() {
        let vars = ["email": email.trimmed, "role": role]
        app.mutate("POST", "/api/tenant/members", ["email": .string(email.trimmed), "role": .string(role)], tr("team.addSuccess", vars)) { email = "" }
    }

    private func remove(_ member: TeamMember) {
        app.confirm("\(tr("team.remove")) \(member.email)?", tr("mobile.removeMember"), action: tr("team.remove"), destructive: true) { [app] in
            app.mutate("DELETE", "/api/tenant/members/\(member.id)", nil, tr("team.removeSuccess", ["email": member.email]))
        }
    }
}
