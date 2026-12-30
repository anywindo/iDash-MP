import Foundation

enum DeviceSheetKind: Identifiable {
    case camera, printer, export, refill, edit, unbind
    case command(RemoteCommandSpec)

    var id: String { "\(self)" }
}
