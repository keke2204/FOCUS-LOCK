import XCTest
@testable import FocusLock

final class FocusLockTests: XCTestCase {

    func testResetScheduleServiceAnchorsBeforeResetToPreviousDayKey() {
        var utcCalendar = Calendar(identifier: .gregorian)
        utcCalendar.timeZone = TimeZone(secondsFromGMT: 0)!
        let service = ResetScheduleService(calendar: utcCalendar)

        let dateComponents = DateComponents(year: 2026, month: 12, day: 8, hour: 2, minute: 30)
        let now = utcCalendar.date(from: dateComponents)!
        let window = service.resolveWindow(now: now, resetHour: 4, resetMinute: 0)

        XCTAssertEqual(window.dayKey, "2026-12-07")
    }
}
