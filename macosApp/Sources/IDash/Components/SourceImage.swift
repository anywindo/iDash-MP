import SwiftUI

struct SourceImage: View {
    let src: String
    var fill = false
    var label = ""
    var fallback = ""
    var maxDim = 1280
    @State private var image: CGImage?
    @State private var failed = false

    var body: some View {
        ZStack {
            if let image, !src.isEmpty {
                Color.clear
                    .overlay {
                        Image(decorative: image, scale: 1).resizable().aspectRatio(contentMode: fill ? .fill : .fit)
                    }
                    .clipped()
                    .accessibilityElement()
                    .accessibilityLabel(label)
                    .accessibilityHidden(label.isEmpty)
            } else if src.isEmpty || failed {
                if !fallback.isEmpty || src.hasPrefix("http") {
                    VStack(spacing: 6) {
                        Image(systemName: "photo").font(.title2)
                        if !fallback.isEmpty { Text(fallback).font(.caption).multilineTextAlignment(.center) }
                    }
                    .foregroundStyle(.tertiary)
                } else {
                    Color.clear
                }
            } else {
                ProgressView().controlSize(.small)
            }
        }
        .task(id: src) { await load() }
    }

    private func load() async {
        guard !src.isEmpty else { image = nil; return }
        failed = false
        let loaded = try? await ImageStore.shared.image(src, maxDim: maxDim)
        guard !Task.isCancelled else { return }
        image = loaded
        failed = loaded == nil
    }
}
