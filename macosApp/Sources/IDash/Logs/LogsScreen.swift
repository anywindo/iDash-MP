import SwiftUI

struct LogsScreen: View {
    var body: some View {
        Loadable(method: "logs", poll: 30, live: ["device_usage_logs", "device_commands"]) { (list: LogList) in LogsContent(list: list) }
    }
}
