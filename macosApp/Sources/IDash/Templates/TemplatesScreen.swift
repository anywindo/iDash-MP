import SwiftUI

struct TemplatesScreen: View {
    var body: some View {
        Loadable(method: "templates") { (list: TemplateList) in TemplatesContent(list: list) }
    }
}
