import AppKit

final class AppDelegate: NSObject, NSApplicationDelegate {
    let model = AppModel()

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { true }

    func applicationShouldTerminate(_ sender: NSApplication) -> NSApplication.TerminateReply {
        guard model.editor?.hasUnsavedWork == true else { return .terminateNow }
        let alert = NSAlert()
        alert.messageText = tr("mobile.quitTitle")
        alert.informativeText = tr("mobile.discardBody")
        alert.addButton(withTitle: tr("common.cancel"))
        alert.addButton(withTitle: tr("mobile.discard")).hasDestructiveAction = true
        return alert.runModal() == .alertSecondButtonReturn ? .terminateNow : .terminateCancel
    }
}
