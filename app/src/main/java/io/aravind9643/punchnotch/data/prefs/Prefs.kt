package io.aravind9643.punchnotch.data.prefs

import android.content.Context
import io.aravind9643.punchnotch.data.local.History
import io.aravind9643.punchnotch.data.remote.ZohoEngine
import io.aravind9643.punchnotch.util.Clock
import io.aravind9643.punchnotch.util.today

/** Persisted settings. */
class Prefs(context: Context) {

    companion object {
        /** Rolling log cap. The UI says so when entries have been dropped. */
        const val LOG_LIMIT = 200

        /**
         * Guards every read-modify-write against this preferences file.
         *
         * Shared rather than per-instance: Prefs and History are constructed
         * freely — in the UI, the engine and the alarm receiver — so a lock
         * held by one object would protect nothing from another.
         */
        val WRITE_LOCK = Any()
    }

    // "zoho" is the file name 1.0.0 stored everything in; renaming it would lose every setting.
    private val sp = context.getSharedPreferences("zoho", Context.MODE_PRIVATE)

    var zohoUrl: String
        get() = sp.getString("zohoUrl", ZohoEngine.DEFAULT_URL) ?: ZohoEngine.DEFAULT_URL
        set(v) = sp.edit().putString("zohoUrl", v).apply()

    /**
     * False until the setup walkthrough has been completed.
     *
     * Gates the main UI: without a signed-in session every status read
     * fails, and a first run that only shows errors explains nothing.
     *
     * The default is derived from whether an attendance URL is already
     * stored, so an install that predates the walkthrough is treated as set
     * up rather than being asked for something it already has. A URL is only
     * ever written once sign-in has succeeded, so its presence is a fair
     * proxy for a working setup.
     */
    var setupDone: Boolean
        get() = sp.getBoolean("setupDone", zohoUrl.isNotBlank())
        set(v) = sp.edit().putBoolean("setupDone", v).apply()

    /**
     * The attendance state at the previous read, "" before the first.
     *
     * Comparing against it turns a plain status read into evidence that a
     * punch happened — including punches made on Zoho's own site, which the
     * app would otherwise never record.
     */
    var lastSeenState: String
        get() = sp.getString("lastSeenState", "") ?: ""
        set(v) = sp.edit().putString("lastSeenState", v).apply()

    var confirmBeforePunch: Boolean
        get() = sp.getBoolean("confirmBeforePunch", true)
        set(v) = sp.edit().putBoolean("confirmBeforePunch", v).apply()

    /** Status re-read interval while the app is foregrounded, 1-120 min. */
    var pollMinutes: Int
        get() = sp.getInt("pollMinutes", 5)
        set(v) = sp.edit().putInt("pollMinutes", v.coerceIn(1, 120)).apply()

    /** "lat,lon" reported to Zoho; blank denies location. */
    var geolocation: String
        get() = sp.getString("geolocation", "") ?: ""
        set(v) = sp.edit().putString("geolocation", v.trim()).apply()

    var notify: Boolean
        get() = sp.getBoolean("notify", true)
        set(v) = sp.edit().putBoolean("notify", v).apply()

    var showSeconds: Boolean
        get() = sp.getBoolean("showSeconds", true)
        set(v) = sp.edit().putBoolean("showSeconds", v).apply()

    /** Validates a "lat,lon[,accuracy]" string; null when acceptable. */
    fun geolocationProblem(v: String): String? {
        if (v.isBlank()) return null                  // blank = deny, valid
        val p = v.split(",").map { it.trim().toFloatOrNull() }
        if (p.size !in 2..3 || p.any { it == null }) {
            return "Use \"lat,lon\" or \"lat,lon,accuracy\""
        }
        if (p[0]!! < -90 || p[0]!! > 90) return "Latitude must be between -90 and 90"
        if (p[1]!! < -180 || p[1]!! > 180) return "Longitude must be between -180 and 180"
        return null
    }

    var scheduleEnabled: Boolean
        get() = sp.getBoolean("scheduleEnabled", false)
        set(v) = sp.edit().putBoolean("scheduleEnabled", v).apply()

    /**
     * The two punches are armed independently, because they answer different
     * situations: checked in by hand but away at going-home time, or away at
     * start time but present later. Either can be scheduled without the other.
     */
    var scheduleIn: Boolean
        get() = sp.getBoolean("scheduleIn", true)
        set(v) = sp.edit().putBoolean("scheduleIn", v).apply()

    var scheduleOut: Boolean
        get() = sp.getBoolean("scheduleOut", true)
        set(v) = sp.edit().putBoolean("scheduleOut", v).apply()

    /** "HH:mm" */
    var inTime: String
        get() = sp.getString("inTime", "09:58") ?: "09:58"
        set(v) = sp.edit().putString("inTime", v).apply()

    var outTime: String
        get() = sp.getString("outTime", "20:21") ?: "20:21"
        set(v) = sp.edit().putString("outTime", v).apply()

    /** "days" | "weekdays" | "daily" | "once". */
    var mode: String
        get() = sp.getString("mode", "days") ?: "days"
        set(v) = sp.edit().putString("mode", v).apply()

    /** yyyy-MM-dd, used only when mode is "once". */
    var onceDate: String
        get() = sp.getString("onceDate", "") ?: ""
        set(v) = sp.edit().putString("onceDate", v).apply()

    /**
     * Dates (yyyy-MM-dd) to skip without disarming the schedule.
     *
     * Leave and holidays are the common case: turning the whole schedule off
     * risks forgetting to turn it back on, which is worse than a missed punch.
     */
    // Read-modify-written by the UI when adding or removing a date, but only
    // ever from the main thread, so it needs no lock — unlike the log and
    // the day history, which the alarm receiver also writes.
    var skipDates: Set<String>
        get() = sp.getStringSet("skipDates", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("skipDates", v).apply()

    /** Drops skip dates that have passed, so the set cannot grow forever. */
    fun pruneSkipDates() {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(Clock.date())
        val kept = skipDates.filter { it >= today }.toSet()
        if (kept.size != skipDates.size) skipDates = kept
    }

    fun isSkipped(date: String) = skipDates.contains(date)

    /**
     * Retries left for the punch currently being attempted.
     *
     * A scheduled punch that fails (no network, expired session) would
     * otherwise be lost until the next day.
     */
    var retriesLeft: Int
        get() = sp.getInt("retriesLeft", 0)
        set(v) = sp.edit().putInt("retriesLeft", v).apply()

    /**
     * When each armed alarm is due, as epoch millis; 0 when not armed.
     *
     * An alarm that never fires leaves no trace at all — Doze, a force stop
     * or a powered-off phone simply drop it, and silence is indistinguishable
     * from success. Recording the due time lets a later read notice that the
     * moment passed without a punch.
     */
    fun dueAt(action: String): Long = sp.getLong("dueAt_$action", 0L)

    fun setDueAt(action: String, whenMs: Long) =
        sp.edit().putLong("dueAt_$action", whenMs).apply()

    fun clearDueAt(action: String) = sp.edit().remove("dueAt_$action").apply()

    /** Days as a set of java.util.Calendar day constants (1=Sun..7=Sat). */
    var days: Set<Int>
        get() = (sp.getStringSet("days", null) ?: setOf("2", "3", "4", "5", "6", "7"))
            .mapNotNull { it.toIntOrNull() }.toSet()
        set(v) = sp.edit().putStringSet("days", v.map { it.toString() }.toSet()).apply()

    /**
     * Rolling log, newest last, capped.
     *
     * Synchronised because this is a read-modify-write: a scheduled punch
     * runs on its own coroutine while the UI's poll loop may be writing, and
     * without the lock both would read the same old value and the later
     * write would silently discard the other's entry. `commit()` rather than
     * `apply()` so the write is on disk before the lock is released —
     * `apply()` is asynchronous, which would let the next reader see stale
     * content and reintroduce the same loss.
     */
    fun log(level: String, message: String) {
        val stamp = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US)
            .format(Clock.date())
        val line = "[$stamp] $level $message"
        synchronized(WRITE_LOCK) {
            val existing = sp.getString("log", "") ?: ""
            val rows = (existing.split("\n").filter { it.isNotBlank() } + line)
                .takeLast(LOG_LIMIT)
            sp.edit().putString("log", rows.joinToString("\n")).commit()
        }
    }

    fun logLines(): List<String> =
        (sp.getString("log", "") ?: "").split("\n").filter { it.isNotBlank() }.reversed()

    fun clearLog() = sp.edit().putString("log", "").apply()
}
