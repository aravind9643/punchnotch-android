package io.aravind9643.punchnotch.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.aravind9643.punchnotch.data.prefs.Prefs
import io.aravind9643.punchnotch.util.Clock
import java.util.Calendar

/**
 * Schedules the daily punches.
 *
 * Android offers no guaranteed wake-and-run alarm, so this uses
 * setExactAndAllowWhileIdle — the strongest guarantee available —
 * and re-arms after each firing. Even so, delivery is best-effort: Doze and
 * vendor battery managers (Xiaomi, Samsung, OnePlus and others) can delay or
 * drop alarms outright. The UI states this rather than implying certainty.
 */
object PunchScheduler {

    private const val ACTION_PUNCH = "io.aravind9643.punchnotch.PUNCH"
    private const val EXTRA_ACTION = "action"

    private fun requestCode(action: String) = if (action == "in") 1001 else 1002

    private fun intentFor(context: Context, action: String): PendingIntent {
        val i = Intent(context, PunchReceiver::class.java).apply {
            this.action = ACTION_PUNCH
            putExtra(EXTRA_ACTION, action)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, requestCode(action), i, flags)
    }

    const val MAX_RETRIES = 3
    private const val RETRY_DELAY_MS = 5 * 60 * 1000L

    private fun dateKey(c: Calendar) = java.text.SimpleDateFormat(
        "yyyy-MM-dd", java.util.Locale.US
    ).format(c.time)

    /**
     * Next occurrence that is not a skipped date.
     *
     * Skipping is applied here rather than at fire time so the UI can show
     * the date that will actually be used.
     */
    fun nextUnskipped(
        hhmm: String,
        days: Set<Int>,
        mode: String,
        onceDate: String,
        skip: Set<String>,
    ): Calendar? {
        var from = Clock.calendar()
        // At most a fortnight of consecutive skips; beyond that the schedule
        // is effectively off and saying so is more honest than searching on.
        repeat(14) {
            val next = nextTrigger(hhmm, days, from, mode, onceDate) ?: return null
            if (!skip.contains(dateKey(next))) return next
            // Resume the search just after the skipped occurrence.
            from = (next.clone() as Calendar).apply { add(Calendar.MINUTE, 1) }
        }
        return null
    }

    /** Schedules a retry shortly after a failed punch. */
    fun scheduleRetry(context: Context, action: String) {
        val prefs = Prefs(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = Clock.now() + RETRY_DELAY_MS
        val pi = intentFor(context, action)
        // Move the due time forward, or the retry still in flight would be
        // reported as a missed punch.
        prefs.setDueAt(action, at)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
        }
        prefs.log(
            "INFO",
            "check-$action retry in ${RETRY_DELAY_MS / 60000} min " +
                "(${prefs.retriesLeft} left)"
        )
    }

    /** Which weekdays a mode covers. */
    fun daysForMode(mode: String, chosen: Set<Int>): Set<Int> = when (mode) {
        "daily" -> setOf(1, 2, 3, 4, 5, 6, 7)
        "weekdays" -> setOf(2, 3, 4, 5, 6)          // Mon-Fri
        else -> chosen
    }

    /**
     * Next occurrence of hh:mm.
     *
     * For "once" the date is fixed, so it either lies ahead or there is no
     * next run at all; every other mode repeats weekly.
     */
    fun nextTrigger(
        hhmm: String,
        days: Set<Int>,
        from: Calendar = Clock.calendar(),
        mode: String = "days",
        onceDate: String = "",
    ): Calendar? {
        val parts = hhmm.split(":").mapNotNull { it.toIntOrNull() }
        if (parts.size != 2) return null

        if (mode == "once") {
            val d = onceDate.split("-").mapNotNull { it.toIntOrNull() }
            if (d.size != 3) return null
            val c = (from.clone() as Calendar).apply {
                set(d[0], d[1] - 1, d[2], parts[0], parts[1])
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return if (c.timeInMillis > from.timeInMillis) c else null
        }

        if (days.isEmpty()) return null

        // Look ahead a full week; the first matching day/time wins.
        for (offset in 0..7) {
            val c = (from.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, parts[0])
                set(Calendar.MINUTE, parts[1])
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis <= from.timeInMillis) continue
            if (c.get(Calendar.DAY_OF_WEEK) in days) return c
        }
        return null
    }

    /**
     * Arms the alarms.
     *
     * [quiet] suppresses the log entry for routine re-arms (app launch, and
     * after each firing). Without it every launch adds a line saying nothing
     * changed, pushing real events out of the capped log.
     */
    fun schedule(context: Context, quiet: Boolean = false) {
        val prefs = Prefs(context)

        // A retry is in flight, and cancel() below would destroy its alarm.
        // Routine re-arms (app launch) must not interrupt a retry sequence.
        if (quiet && prefs.retriesLeft in 1 until MAX_RETRIES) return

        cancel(context)
        if (!prefs.scheduleEnabled) return

        prefs.pruneSkipDates()
        // Fresh arm, so the next firing gets a full retry budget.
        prefs.retriesLeft = MAX_RETRIES

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val days = daysForMode(prefs.mode, prefs.days)
        val skip = prefs.skipDates

        // Only the punches the user actually asked for. Scheduling check-out
        // alone is a real case: checked in by hand, away at going-home time.
        val wanted = buildList {
            if (prefs.scheduleIn) add("in" to prefs.inTime)
            if (prefs.scheduleOut) add("out" to prefs.outTime)
        }

        // Anything not re-armed below is no longer pending, so forget its due
        // time rather than leaving a stale one to be reported as missed.
        for (action in listOf("in", "out")) prefs.clearDueAt(action)

        for ((action, time) in wanted) {
            val next = nextUnskipped(time, days, prefs.mode, prefs.onceDate, skip)
                ?: continue
            val pi = intentFor(context, action)
            val at = next.timeInMillis
            prefs.setDueAt(action, at)

            // setExactAndAllowWhileIdle is the only variant that fires during
            // Doze; setRepeating would be inexact and is not Doze-exempt.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
            // Date.toString() gives "Wed Sep 09 20:22:36 GMT+05:30 2026",
            // which wraps and buries the message in the log view.
            if (!quiet) {
                val stamp = java.text.SimpleDateFormat(
                    "EEE d MMM, h:mm a", java.util.Locale.getDefault()
                ).format(java.util.Date(at))
                prefs.log("INFO", "check-$action scheduled for $stamp")
            }
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (action in listOf("in", "out")) am.cancel(intentFor(context, action))
    }

    /** True when the OS will let us set exact alarms (Android 12+ gates it). */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }
}
