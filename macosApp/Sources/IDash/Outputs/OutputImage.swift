import SwiftUI

struct OutputImage: View {
    let output: PhotoOutput
    var compact = false
    var maxDim = 600
    var body: some View {
        SourceImage(src: output.preview, fill: compact, label: output.name,
                    fallback: compact ? "" : tr(output.active ? "outputs.noPreview" : "outputs.mediaExpired"), maxDim: maxDim)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(.quaternary)
    }
}
