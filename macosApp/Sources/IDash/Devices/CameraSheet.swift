import SwiftUI

struct CameraSheet: View {
    @Environment(AppModel.self) private var app
    @Environment(\.dismiss) private var dismiss
    let device: Device
    let pending: CommandItem?
    private let saved: JSONObject
    @State private var camera: String

    init(device: Device, pending: CommandItem?) {
        self.device = device
        self.pending = pending
        saved = device.hardware.obj("cameraSettings")
        _camera = State(initialValue: saved.str("deviceId"))
    }

    private var cameras: [JSONObject] { device.hardware.objs("cameras") }
    private var label: String {
        cameras.first { $0.str("deviceId") == camera }?.str("label") ?? (camera == saved.str("deviceId") ? saved.str("deviceLabel") : "")
    }
    private var options: [Option] {
        var list = [Option(id: "", label: tr("devices.systemDefaultOption"))]
        let old = saved.str("deviceId")
        if !old.isEmpty && !cameras.contains(where: { $0.str("deviceId") == old }) {
            list.append(Option(id: old, label: "\(saved.str("deviceLabel").orNil ?? tr("devices.savedCamera")) \(tr("devices.notDetected"))"))
        }
        for (i, c) in cameras.enumerated() {
            list.append(Option(id: c.str("deviceId"), label: c.str("label").orNil ?? tr("devices.cameraN", ["n": i + 1])))
        }
        return list
    }

    var body: some View {
        let test = device.hardware["cameraTest"]?.object
        FormSheet(title: tr("devices.cameraTitle"), confirm: tr("devices.applyToKiosk"), height: 580, action: apply) {
            Text("\(tr("devices.cameraDescBefore")) \(device.name)\(tr("devices.cameraDescAfter"))")
            Section {
                OptionPicker(tr("devices.cameraDevice"), $camera, options)
                if cameras.isEmpty { Hint(tr("devices.camerasUnavailable")) }
                Button(tr("devices.cmdTestCamera"), systemImage: "camera", action: runTest).disabled(app.busy)
            }
            if pending != nil || test != nil { result(test) }
        }
    }

    private func result(_ test: JSONObject?) -> some View {
        Section {
            if let pending, test?.str("commandId") != pending.id {
                HStack { ProgressView().controlSize(.small); Hint(tr("devices.capturingSnapshot")) }
            } else if let test, test.bool("ok") {
                SourceImage(src: test.str("snapshotDataUrl"), label: tr("devices.cameraSnapshotAlt")).frame(height: 200)
                Hint((test.str("deviceLabel").orNil ?? tr("devices.activeCamera")) + (test.int("width") > 0 && test.int("height") > 0 ? " · \(test.int("width"))×\(test.int("height"))" : ""))
            } else {
                Text(test?.str("error").orNil ?? tr("devices.cameraTestFailed")).foregroundStyle(.red)
            }
        } header: {
            HStack { Text(tr("devices.cameraTestResult")); Spacer(); Text(device.hardware.str("cameraTestedAt")).fontWeight(.regular) }
        }
    }

    private func runTest() { app.command(device, "test_camera", camera.isEmpty ? [:] : ["deviceId": .string(camera)]) }

    private func apply() {
        app.command(device, "update_hardware_settings", ["cameraSettings": ["deviceId": .string(camera), "deviceLabel": .string(label)]]) { dismiss() }
    }
}
