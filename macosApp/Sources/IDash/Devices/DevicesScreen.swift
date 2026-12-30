import SwiftUI

struct DevicesScreen: View {
    @AppStorage("autoRefresh") private var auto = true
    var body: some View {
        Loadable(method: "devices", poll: auto ? 15 : 0, live: ["kiosk_devices"]) { (devices: [Device]) in
            DeviceGrid(devices: devices, auto: $auto)
        }
    }
}
