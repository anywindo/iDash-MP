import SwiftUI

struct KioskScreen: View {
    let page: KioskPage
    var body: some View {
        Loadable(method: "kiosk", args: ["page": .string(page.rawValue)], poll: 20, live: ["kiosk_devices"]) { (devices: [Device]) in
            KioskForm(page: page, devices: devices)
        }
    }
}
