import SwiftUI

struct OverviewScreen: View {
    var body: some View {
        Loadable(method: "overview", poll: 60, live: ["transactions"]) { (data: Overview) in
            OverviewContent(data: data)
        }
    }
}
