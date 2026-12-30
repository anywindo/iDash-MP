import SwiftUI

struct FilterBar<Content: View>: View {
    @ContentBuilder var content: Content
    var body: some View {
        HStack(spacing: 12) { content }
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 20)
            .padding(.vertical, 10)
    }
}
