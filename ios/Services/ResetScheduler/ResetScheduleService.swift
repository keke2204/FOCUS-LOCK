import Foundation

public struct DailyResetWindow {
    public let dayKey: String
    public let periodStart: Date
    public let nextReset: Date
}

public final class ResetScheduleService {
    private let calendar: Calendar

    public init(calendar: Calendar = .current) {
        self.calendar = calendar
    }

    public func resolveWindow(now: Date = Date(), resetHour: Int, resetMinute: Int) -> DailyResetWindow {
        var components = calendar.dateComponents([.year, .month, .day], from: now)
        components.hour = max(0, min(23, resetHour))
        components.minute = max(0, min(59, resetMinute))
        components.second = 0

        let todayReset = calendar.date(from: components) ?? now
        let periodStart = now >= todayReset
            ? todayReset
            : (calendar.date(byAdding: .day, value: -1, to: todayReset) ?? todayReset)
        let nextReset = calendar.date(byAdding: .day, value: 1, to: periodStart) ?? periodStart

        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withFullDate]
        formatter.timeZone = calendar.timeZone

        return DailyResetWindow(
            dayKey: formatter.string(from: periodStart),
            periodStart: periodStart,
            nextReset: nextReset
        )
    }
}
