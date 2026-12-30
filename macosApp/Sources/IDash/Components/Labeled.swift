import SwiftUI

/// A form label with secondary explanatory text beneath it.
struct Labeled: View {
    let title: String
    let hint: String?
    init(_ title: String, _ hint: String?) { self.title = title; self.hint = hint }
    var body: some View {
        Text(title)
        if let hint { Text(hint) }
    }
}
