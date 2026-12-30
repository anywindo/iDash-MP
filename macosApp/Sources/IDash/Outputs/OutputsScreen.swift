import SwiftUI

struct OutputsScreen: View {
    var body: some View {
        Loadable(method: "outputs", live: ["shared_outputs"]) { (list: OutputList) in OutputsContent(list: list) }
    }
}
