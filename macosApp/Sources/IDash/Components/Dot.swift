import SwiftUI

struct Dot: View {
    let tone: Tone
    init(_ tone: Tone) { self.tone = tone }
    init(online: Bool) { tone = online ? .ok : .neutral }
    var body: some View {
        Circle().fill(tone == .neutral ? Color.secondary.opacity(0.5) : tone.color).frame(width: 8, height: 8)
            .accessibilityHidden(true)
    }
}
