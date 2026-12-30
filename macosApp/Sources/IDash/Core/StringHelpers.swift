import Foundation

nonisolated extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    var isBlank: Bool { trimmed.isEmpty }
    var digits: String { String(filter { $0.isASCII && $0.isNumber }.prefix(9)) }
    var orNil: String? { trimmed.isEmpty ? nil : trimmed }
    func limit(_ count: Int) -> String { self.count > count ? String(prefix(count)) : self }
}

nonisolated extension Date {
    private static var wib: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = wibZone
        return calendar
    }
    static let wibZone = TimeZone(secondsFromGMT: 7 * 3600)!

    /// yyyy-MM-dd in Western Indonesia Time, which the dashboard uses throughout.
    var wibDay: String {
        let c = Date.wib.dateComponents([.year, .month, .day], from: self)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
    var wibTime: String {
        let c = Date.wib.dateComponents([.hour, .minute], from: self)
        return String(format: "%02d:%02d", c.hour!, c.minute!)
    }
    static func wibTime(_ text: String) -> Date {
        let parts = text.split(separator: ":").compactMap { Int($0) }
        return wib.date(from: DateComponents(year: 2026, month: 1, day: 1, hour: parts.first ?? 9, minute: parts.last ?? 0)) ?? .now
    }
}
