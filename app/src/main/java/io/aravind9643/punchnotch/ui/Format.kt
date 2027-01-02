package io.aravind9643.punchnotch.ui

import io.aravind9643.punchnotch.Clock
import io.aravind9643.punchnotch.PunchScheduler
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Calendar
import java.util.Locale

fun today(): LocalDate = dateOf(Clock.now())

fun dateOf(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

/** "HH:mm" as minutes since midnight, or null when it is not a time. */
fun minutesOf(hhmm: String?): Int? {
    val p = hhmm?.split(":")?.map { it.toIntOrNull() } ?: return null
    return (p.getOrNull(0) ?: return null) * 60 + (p.getOrNull(1) ?: return null)
}

fun minutesNow(): Int = Clock.calendar().let {
    it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
}

/** "09:58" -> "9:58 AM", or unchanged on a 24-hour phone. */
fun timeLabel(hhmm: String, h24: Boolean): String {
    val m = minutesOf(hhmm) ?: return hhmm
    if (h24) return "%02d:%02d".format(m / 60, m % 60)
    val h = (m / 60 % 12).let { if (it == 0) 12 else it }
    return "$h:%02d %s".format(m % 60, if (m < 720) "AM" else "PM")
}

/** Short axis label: "9 AM" or "09". */
fun hourLabel(hour: Int, h24: Boolean): String {
    val h = hour % 24
    if (h24) return "%02d".format(h)
    return "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"
}

fun duration(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    return if (h == 0) "${m}m" else "${h}h %02dm".format(m)
}

/** "Today", "Yesterday", "Tomorrow", else "Wed 10 Sep" (year if not this one). */
fun dayLabel(date: LocalDate, today: LocalDate = today()): String =
    when (ChronoUnit.DAYS.between(today, date)) {
        0L -> "Today"
        -1L -> "Yesterday"
        1L -> "Tomorrow"
        else -> date.format(
            DateTimeFormatter.ofPattern(
                if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", Locale.getDefault()
            )
        )
    }

fun dayLabel(iso: String): String =
    runCatching { dayLabel(LocalDate.parse(iso)) }.getOrDefault(iso)

/** "Tomorrow, 9:58 AM". */
fun whenLabel(at: Calendar, h24: Boolean): String {
    val t = "%02d:%02d".format(at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE))
    return "${dayLabel(dateOf(at.timeInMillis))}, ${timeLabel(t, h24)}"
}

fun agoLabel(then: Long, now: Long = Clock.now()): String {
    val min = (now - then) / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        else -> "${min / 60} h ago"
    }
}

/** The seven days of the week holding [day], starting where the locale does. */
fun weekOf(day: LocalDate, locale: Locale = Locale.getDefault()): List<LocalDate> {
    val first = day.with(WeekFields.of(locale).dayOfWeek(), 1)
    return (0L..6L).map { first.plusDays(it) }
}

/** java.util.Calendar numbering (1 = Sunday), as the schedule stores it. */
fun DayOfWeek.calendarDay(): Int = value % 7 + 1

fun dayName(calendarDay: Int, style: TextStyle = TextStyle.SHORT): String =
    DayOfWeek.of(if (calendarDay == 1) 7 else calendarDay - 1)
        .getDisplayName(style, Locale.getDefault())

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

private fun String.lowerFirst() =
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

/** "Thursday, 17 September". */
fun longDate(d: LocalDate): String =
    d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))

/** "17 Sep". */
fun shortDate(d: LocalDate): String =
    d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
