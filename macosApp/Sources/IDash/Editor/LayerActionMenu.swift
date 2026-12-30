import SwiftUI

struct LayerActionMenu: View {
    @Environment(EditorModel.self) private var model
    var body: some View {
        let groups = LayerAction.available(model)
        ForEach(groups, id: \.self) { group in
            if group != groups.first { Divider() }
            ForEach(group) { action in
                Button(action.title) { action.run(model) }.disabled(!action.enabled(model))
            }
        }
    }
}
