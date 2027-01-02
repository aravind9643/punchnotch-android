package io.aravind9643.punchnotch.feature.schedule

import io.aravind9643.punchnotch.util.calendarDay
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.service.PunchScheduler
import io.aravind9643.punchnotch.util.dayLabel
import io.aravind9643.punchnotch.util.dayName
import io.aravind9643.punchnotch.util.timeLabel
import io.aravind9643.punchnotch.util.today
import io.aravind9643.punchnotch.util.weekOf

/** The schedule in one sentence, the way you would say it to someone. */
fun describe(s: AppState.Schedule, h24: Boolean): String {
    val what = when {
        s.punchIn && s.punchOut ->
            "Checks in at ${timeLabel(s.inTime, h24)} and out at ${timeLabel(s.outTime, h24)}"
        s.punchIn -> "Checks in at ${timeLabel(s.inTime, h24)}"
        s.punchOut -> "Checks out at ${timeLabel(s.outTime, h24)}"
        else -> return "Nothing is scheduled."
    }
    val chosen = PunchScheduler.daysForMode(s.mode, s.days)
    val days = when {
        s.mode == "once" ->
            if (s.onceDate.isBlank()) "once" else "once, ${dayLabel(s.onceDate).lowerFirst()}"
        chosen.size == 7 -> "every day"
        chosen == setOf(2, 3, 4, 5, 6) -> "Monday to Friday"
        chosen == setOf(2, 3, 4, 5, 6, 7) -> "Monday to Saturday"
        else -> "on " + weekOf(today()).map { it.dayOfWeek.calendarDay() }
            .filter { it in chosen }.joinToString(", ") { dayName(it) }
    }
    return "$what, $days."
}

fun String.lowerFirst() =
    if (this == "Today" || this == "Tomorrow") lowercase() else this

/** Why [s] cannot be turned on, or null when it can. */
fun problemWith(s: AppState.Schedule): String? {
    fun passed(time: String) = PunchScheduler.nextTrigger(
        time, PunchScheduler.daysForMode(s.mode, s.days), mode = s.mode, onceDate = s.onceDate,
    ) == null
    return when {
        !s.punchIn && !s.punchOut -> "Turn on check-in, check-out or both."
        s.mode == "days" && s.days.isEmpty() -> "Pick at least one day."
        s.mode == "once" && s.onceDate.isBlank() -> "Pick a date."
        s.punchIn && s.punchOut && s.inTime == s.outTime ->
            "Check-in and check-out can't be at the same time."
        s.mode == "once" && s.punchIn && passed(s.inTime) -> "That check-in time has already passed."
        s.mode == "once" && s.punchOut && passed(s.outTime) -> "That check-out time has already passed."
        else -> null
    }
}
