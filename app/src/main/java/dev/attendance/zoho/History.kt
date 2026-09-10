package dev.attendance.zoho

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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

        fun today(): String = dayFormat().format(Date())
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
    ) {
        val worked: String?
            get() = if (workedSeconds < 0) null
                    else "%dh %02dm".format(workedSeconds / 3600, (workedSeconds % 3600) / 60)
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
                )
            }.sortedByDescending { it.date }
        }.getOrDefault(emptyList())
    }

    fun day(date: String): Day? = days().firstOrNull { it.date == date }

    /**
     * Folds an observation into today's row.
     *
     * Called on every status read, so it must be idempotent: the first
     * check-in of the day wins, the last check-out wins, and worked time only
     * ever moves forward. Zoho's counter resets at midnight, so a lower value
     * means a new day rather than lost time.
     */
    fun record(state: String, workedHms: String, at: Date = Date()) {
        val date = dayFormat().format(at)
        val time = timeFormat().format(at)
        val seconds = parseHms(workedHms)

        // Same lock as the log: this rewrites the whole array, so a
        // concurrent scheduled punch and UI poll would otherwise each read
        // the old list and the later write would drop the other's day.
        synchronized(Prefs.WRITE_LOCK) {
            val existing = day(date)
            val updated = Day(
                date = date,
                // First in, last out: a day can have several punches, and the
                // span that matters runs from the earliest to the latest.
                firstIn = existing?.firstIn ?: if (state == "in") time else null,
                lastOut = if (state == "out") time else existing?.lastOut,
                workedSeconds = maxOf(seconds, existing?.workedSeconds ?: -1),
            )

            val others = days().filter { it.date != date }
            write((listOf(updated) + others).take(MAX_DAYS))
        }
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
                }
            )
        }
        // commit(), not apply(): the caller holds the write lock, and an
        // asynchronous write could still be in flight when the lock is
        // released, letting the next reader see the previous value.
        sp.edit().putString(KEY, arr.toString()).commit()
    }

    fun clear() = sp.edit().remove(KEY).apply()

    /** Days in the given window, most recent first, excluding unseen days. */
    fun since(daysBack: Int): List<Day> {
        val cutoff = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysBack)
        }
        val cutoffKey = dayFormat().format(cutoff.time)
        return days().filter { it.date >= cutoffKey }
    }

    /** "07:12:33" -> 25953. Returns -1 when unparseable, meaning unknown. */
    private fun parseHms(hms: String): Int {
        val p = hms.split(":").mapNotNull { it.toIntOrNull() }
        if (p.size < 2) return -1
        return p[0] * 3600 + p[1] * 60 + (p.getOrNull(2) ?: 0)
    }
}
