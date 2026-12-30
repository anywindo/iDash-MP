import Foundation

enum DeviceFilter: String, CaseIterable, Identifiable {
    case all = "filterAll", online = "filterOnline", offline = "filterOffline", maintenance = "filterMaintenance", paper = "filterLowPaper"
    var id: Self { self }

    func matches(_ d: Device) -> Bool {
        switch self {
        case .all: true
        case .online: d.online
        case .offline: !d.online
        case .maintenance: d.maintenance
        case .paper: d.lowPaper
        }
    }
}
