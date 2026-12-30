import SwiftUI

struct Pill: View {
    let badge: StatusBadge
    init(_ badge: StatusBadge) { self.badge = badge }
    init(_ text: String, _ tone: Tone = .neutral) { badge = StatusBadge(text: text, tone: tone) }

    var body: some View {
        Text(badge.text)
            .font(.caption.weight(.medium))
            .lineLimit(1)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .foregroundStyle(badge.tone.color)
            .background(badge.tone.color.opacity(0.14), in: .capsule)
    }
}
