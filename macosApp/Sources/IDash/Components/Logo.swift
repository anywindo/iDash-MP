import SwiftUI

struct Logo: View {
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        BrandImage(name: scheme == .dark ? "logo_dark" : "logo_light").frame(height: 28)
    }
}
