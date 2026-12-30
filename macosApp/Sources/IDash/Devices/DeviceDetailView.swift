import SwiftUI

struct DeviceDetailView: View {
    let id: String
    @State private var sheet: DeviceSheetKind?

    var body: some View {
        Loadable(method: "device", args: ["id": .string(id)], id: id, poll: sheet?.id == "camera" ? 2 : 10, live: ["kiosk_devices", "device_commands"]) { (detail: DeviceDetail) in
            DeviceDetailForm(device: detail.device, commands: detail.commands, sheet: $sheet)
                .navigationTitle(detail.device.name)
                .navigationSubtitle(tr("mobile.deviceDetail"))
                .sheet(item: $sheet) { kind in
                    let pending = detail.commands.first { $0.pending && $0.type == "test_camera" }
                    switch kind {
                    case .camera: CameraSheet(device: detail.device, pending: pending)
                    case .printer: PrinterSheet(device: detail.device)
                    case .export: ExportSheet(device: detail.device)
                    case .refill: RefillSheet(device: detail.device)
                    case .edit: EditDeviceSheet(device: detail.device)
                    case .unbind: UnbindSheet(device: detail.device)
                    case .command(let spec): CommandSheet(device: detail.device, spec: spec)
                    }
                }
        }

    }
}
