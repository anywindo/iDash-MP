import AppKit
import SwiftUI

struct BrandImage: View {
    let name: String
    private static let cache: [String: NSImage] = Dictionary(uniqueKeysWithValues: ["app_mark", "logo_dark", "logo_light"].compactMap { key in
        NSImage(contentsOf: Assets.url("brand/\(key).png")).map { (key, $0) }
    })

    var body: some View {
        if let image = Self.cache[name] {
            Image(nsImage: image).resizable().scaledToFit().accessibilityLabel("iBooth")
        }
    }
}
