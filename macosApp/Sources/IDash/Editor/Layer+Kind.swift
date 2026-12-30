import SwiftUI

extension Layer {
    var kindLabel: String { Localizer.shared.strings["editor.layerTypes.\(type)"] ?? type }
}
