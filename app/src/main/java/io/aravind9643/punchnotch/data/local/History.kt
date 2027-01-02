package io.aravind9643.punchnotch.data.local

import android.content.Context
import io.aravind9643.punchnotch.data.prefs.Prefs
import io.aravind9643.punchnotch.util.Clock
import io.aravind9643.punchnotch.util.today
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * A day-by-day record of attendance, kept apart from the log.
 *
 * The log is a rolling text buffer capped at a couple of hundred entries, so
 * last month's hours fall off the end and what remains has to be recovered by
 * parsing prose. This stores one row per day instead: small, structured, and
 * durable enough to answer "how many hours last week".
 *
 * Worked time comes from Zoho's own counter rather than being derived from
 * punch timestamps, so it matches what payroll sees — including any
 * adjustment made on the website.
 */
class History(context: Context) {

    companion object {
        /** Roughly a year of working days. Far past any useful question. */
        const val MAX_DAYS = 400

        private const val KEY = "history"

        private fun dayFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        private fun timeFormat() = SimpleDateFormat("HH:mm", Locale.US)

        fun today(): String = dayFormat().format(Clock.date())
    }

    /**
     * One day's attendance.
     *
     * [workedSeconds] is -1 when unknown, which is different from a genuine
     * zero: a day never observed should not read as a day with no hours.
     */
    data class Day(
        val date: String,            // yyyy-MM-dd
        val firstIn: String?,        // HH:mm, first check-in seen
        val lastOut: String?,        // HH:mm, last check-out seen
        val workedSeconds: Int,
        val lastState: String = "",  // state at the latest read of the day
    ) {
        /** Worked time in seconds, or null when unknown or none. */
        val hours: Int? get() = workedSeconds.takeIf { it > 0 }
    }

    private val sp = context.getSharedPreferences("zoho", Context.MODE_PRIVATE)

    fun days(): List<Day> {
        val raw = sp.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Day(
                    date = o.optString("d"),
                    firstIn = o.optString("i").ifBlank { null },
                    lastOut = o.optString("o").ifBlank { null },
                    workedSeconds = o.optInt("w", -1),
                    lastState = o.optString("s"),
                )
            }.sortedByDescending { it.date }
        }.getOrDefault(emptyList())
    }

    fun day(date: String): Day? = days().firstOrNull { it.date == date }

    /**
     * Folds an observation into today's row.
     *
     * Called on every status read, so it must be idempotent. Times only move
     * when the state does: a read at 10 pm that still says "out" is not a
     * check-out at 10 pm.
     *
     * Someone already checked in at the first read of the day arrived
     * earlier than now, so the check-in is placed by counting Zoho's worked
     * time back from the present.
     */
    fun record(state: String, workedHms: String, at: Date = Clock.date()) {
        val date = dayFormat().format(at)
        val time = timeFormat().format(at)
        val seconds = parseHms(workedHms)

        // Same lock as the log: this rewrites the whole array, so a
        // concurrent scheduled punch and UI poll would otherwise each read
        // the old list and the later write would drop the other's day.
        synchronized(Prefs.WRITE_LOCK) {
            val existing = day(date)
            // A day off: checked out with nothing worked is not attendance.
            if (existing == null && state == "out" && seconds <= 0) return

            val updated = Day(
                date = date,
                firstIn = existing?.firstIn
                    ?: if (state == "in") startedAt(at, seconds) else null,
                lastOut = if (state == "out" && existing?.lastState == "in") time
                          else existing?.lastOut,
                workedSeconds = maxOf(seconds, existing?.workedSeconds ?: -1),
                lastState = state,
            )

            val others = days().filter { it.date != date }
            write((listOf(updated) + others).take(MAX_DAYS))
        }
    }

    /** [at] minus the time already worked, never before midnight. */
    private fun startedAt(at: Date, workedSeconds: Int): String {
        val start = Date(at.time - maxOf(workedSeconds, 0) * 1000L)
        return if (dayFormat().format(start) == dayFormat().format(at))
            timeFormat().format(start) else "00:00"
    }

    private fun write(days: List<Day>) {
        val arr = JSONArray()
        for (d in days) {
            arr.put(
                JSONObject().apply {
                    put("d", d.date)
                    put("i", d.firstIn ?: "")
                    put("o", d.lastOut ?: "")
                    put("w", d.workedSeconds)
                    put("s", d.lastState)
                }
            )
        }
        // commit(), not apply(): the caller holds the write lock, and an
        // asynchronous write could still be in flight when the lock is
        // released, letting the next reader see the previous value.
        sp.edit().putString(KEY, arr.toString()).commit()
    }

    fun clear() = sp.edit().remove(KEY).apply()

    /** "07:12:33" -> 25953. Returns -1 when unparseable, meaning unknown. */
    fun parseHms(hms: String): Int {
        val p = hms.split(":").mapNotNull { it.toIntOrNull() }
        if (p.size < 2) return -1
        return p[0] * 3600 + p[1] * 60 + (p.getOrNull(2) ?: 0)
    }
}
