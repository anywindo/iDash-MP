import SwiftUI

struct AppCommands: Commands {
    let app: AppModel

    var body: some Commands {
        SidebarCommands()
        CommandGroup(after: .appSettings) {
            if app.phase == .ready { Button(tr("common.logout") + "…", action: app.confirmSignOut) }
        }
        CommandGroup(replacing: .newItem) {
            if let editor = app.editor {
                Button(tr("editor.toolbar.newTemplate")) { editor.showWizard = true }.disabled(!editor.canAct)
                Button(tr("editor.toolbar.uploadFrame"), action: editor.pickFrame).keyboardShortcut("o").disabled(!editor.canAct)
            } else {
                Button(tr("templates.createLocal")) { app.openEditor("local", nil) }
                    .keyboardShortcut("n").disabled(app.phase != .ready)
            }
        }
        CommandGroup(replacing: .saveItem) {
            if let editor = app.editor {
                Button(tr("editor.toolbar.saveTemplate"), action: editor.saveNow).keyboardShortcut("s").disabled(!editor.canAct)
                if editor.isLocal {
                    Button(tr("editor.toolbar.saveAndSync"), action: editor.saveAndSync)
                        .keyboardShortcut("s", modifiers: [.command, .shift]).disabled(!editor.canAct)
                }
                Divider()
                Button(tr("editor.toolbar.backTitle"), action: editor.requestLeave).keyboardShortcut("w")
            } else {
                Button(tr("common.close")) { NSApp.keyWindow?.performClose(nil) }.keyboardShortcut("w")
            }
        }
        CommandGroup(after: .toolbar) {
            if let editor = app.editor {
                Button(tr("editor.canvas.zoomIn"), action: editor.zoomIn).keyboardShortcut("=")
                Button(tr("editor.canvas.zoomOut"), action: editor.zoomOut).keyboardShortcut("-")
                Button(tr("editor.canvas.fitTitle"), action: editor.fit).keyboardShortcut("0")
            } else {
                Button(tr("mobile.refresh"), action: app.refreshManually).keyboardShortcut("r").disabled(app.phase != .ready)
                Button(tr("mobile.back")) { _ = app.path.popLast() }.keyboardShortcut("[").disabled(app.path.isEmpty)
            }
        }
    }
}
