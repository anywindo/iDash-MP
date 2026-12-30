import AppKit
import UniformTypeIdentifiers

extension Desktop {
    static func pickImage() async -> URL? {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.png, .jpeg, .webP, .heic, .gif, .tiff]
        panel.allowsMultipleSelection = false
        return await present(panel)
    }

    static func save(_ data: Data, name: String) async throws -> Bool {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = name
        panel.allowedContentTypes = [.commaSeparatedText]
        guard let url = await present(panel) else { return false }
        try data.write(to: url, options: .atomic)
        return true
    }

    private static func present(_ panel: NSSavePanel) async -> URL? {
        let response: NSApplication.ModalResponse
        if let window = NSApp.keyWindow { response = await panel.beginSheetModal(for: window) } else { response = await panel.begin() }
        return response == .OK ? panel.url : nil
    }
}
