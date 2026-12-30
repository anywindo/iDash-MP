import Charts
import SwiftUI

struct RevenueChart: View {
    let data: Overview
    @State private var days = 7
    @State private var picked: Date?

    private var range: RevenueRange { data.ranges.first { $0.days == days } ?? data.ranges[0] }
    private var points: [RevenueDay] { Array(data.series.suffix(days)) }
    private var selection: RevenueDay? {
        guard let picked else { return nil }
        return points.min { abs($0.date.timeIntervalSince(picked)) < abs($1.date.timeIntervalSince(picked)) }
    }

    var body: some View {
        Card(title: tr("analytics.title")) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    Hint(range.caption)
                    Text(range.total).font(.title.bold()).monospacedDigit()
                    Hint("\(range.count) · \(range.split)")
                }
                Spacer()
                Picker(tr("analytics.title"), selection: $days) {
                    ForEach(data.ranges) { Text($0.label).tag($0.days) }
                }
                .pickerStyle(.segmented).labelsHidden().fixedSize()
            }
            Chart(points) { day in
                BarMark(x: .value("Date", day.date, unit: .day), y: .value("IDR", day.session))
                    .foregroundStyle(by: .value("Type", tr("overview.session")))
                    .opacity(selection == nil || selection == day ? 1 : 0.4)
                    .accessibilityLabel(day.title)
                BarMark(x: .value("Date", day.date, unit: .day), y: .value("IDR", day.reprint))
                    .foregroundStyle(by: .value("Type", tr("overview.reprint")))
                    .opacity(selection == nil || selection == day ? 1 : 0.4)
            }
            .chartForegroundStyleScale([tr("overview.session"): Color.brand, tr("overview.reprint"): Color.teal])
            .chartXSelection(value: $picked)
            .frame(height: 220)
            Text(selection?.title ?? " ").font(.callout.weight(.medium))
        }
    }
}
