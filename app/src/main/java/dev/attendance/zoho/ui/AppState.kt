package dev.attendance.zoho.ui

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.attendance.zoho.History
import dev.attendance.zoho.Prefs
import dev.attendance.zoho.PunchScheduler
import dev.attendance.zoho.ZohoEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Observable app state for the Compose UI.
 *
 * The engine, scheduler and prefs are used as they are — this only holds the
 * results so composables can react to them. Keeping the punch path unchanged
 * matters: it is the part that has been verified against the live page.
 */
class AppState(private val host: Activity) {

    private companion object {
        /**
         * How late an alarm may be before it counts as missed.
         *
         * Doze routinely delays alarms by minutes, and a late punch still
         * succeeds, so this is generous — it is there to catch alarms that
         * never ran at all, not ones that ran behind schedule.
         */
        const val MISSED_GRACE_MS = 15 * 60 * 1000L
    }

    val prefs = Prefs(host)
    val history = History(host)
    private val engine = ZohoEngine(host)

    /** Bumped whenever the day history changes, so summaries recompose. */
    var historyVersion by mutableStateOf(0)
        private set

    // ---- status
    var state by mutableStateOf("unknown")      // "in" | "out" | "unknown"
        private set
    var statusText by mutableStateOf("")
        private set
    var worked by mutableStateOf("")
        private set
    var employeeName by mutableStateOf("")
        private set
    var employeeId by mutableStateOf("")
        private set
    var role by mutableStateOf("")
        private set
    var lastRead by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /**
     * True when the failure was specifically "not signed in".
     *
     * On a first install this is the expected state, and the only useful next
     * action is signing in, so the UI offers it directly instead of leaving
     * the user to find Settings.
     */
    var needsSignIn by mutableStateOf(false)
        private set

    /** Bumped whenever the log changes, so log views recompose. */
    var logVersion by mutableStateOf(0)
        private set

    /** Bumped whenever the schedule changes. */
    var scheduleVersion by mutableStateOf(0)
        private set

    /**
     * Auto-refresh interval, mirrored as state.
     *
     * Reading Prefs directly from a composable would not recompose when it
     * changed, so the poll loop would keep its old interval.
     */
    var pollMinutes by mutableStateOf(prefs.pollMinutes)
        private set

    fun changePollMinutes(v: Int) {
        prefs.pollMinutes = v
        pollMinutes = prefs.pollMinutes      // read back, so clamping applies
    }

    /** "system" | "light" | "dark", mirrored so the theme recomposes. */
    var theme by mutableStateOf(prefs.theme)
        private set

    fun changeTheme(v: String) {
        prefs.theme = v
        theme = v
    }

    /**
     * True when the last refresh failed, so the worked timer is counting on
     * from a reading that may no longer be true.
     */
    var stale by mutableStateOf(false)
        private set

    val canCheckIn get() = !busy && state == "out"
    val canCheckOut get() = !busy && state == "in"

    /** Why the punch buttons are disabled, for the UI to explain. */
    fun punchBlockedReason(action: String): String? = when {
        busy -> "Reading status…"
        state == "unknown" -> "Status unknown — refresh first."
        action == "in" && state == "in" -> "Already checked in."
        action == "out" && state == "out" -> "Already checked out."
        else -> null
    }

    fun refresh(scope: CoroutineScope) {
        if (busy) return
        busy = true

        scope.launch {
            try {
                val s = engine.readStatus(prefs.zohoUrl)
                state = s.state
                statusText = s.status
                worked = s.worked
                employeeName = s.name
                employeeId = s.employeeId
                role = s.role
                error = null
                stale = false
                needsSignIn = false
                lastRead = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(java.util.Date())

                // Every read updates the day's row, so history builds up
                // from ordinary use rather than needing its own schedule.
                history.record(s.state, s.worked)
                historyVersion++

                // Last, so a failure part-way through this block cannot
                // advance the remembered state and swallow a real change.
                noteObservedState(s.state, s.status, s.worked)
                noteMissedPunches()

            } catch (e: ZohoEngine.SessionExpired) {
                // Forget the previous reading: acting on stale state could
                // punch the wrong way.
                state = "unknown"
                worked = ""
                stale = true
                needsSignIn = true
                error = "Not signed in yet."
            } catch (e: Exception) {
                state = "unknown"
                worked = ""
                stale = true
                error = e.message ?: "Could not read status."
            } finally {
                busy = false
            }
        }
    }

    /**
     * Records a state change the app merely *observed*.
     *
     * Punches made on Zoho's own site are invisible to the app otherwise, so
     * the log would show nothing for a day spent working — and the day's
     * summary would read zero while plainly checked in. A read that finds a
     * different state than last time is evidence a punch happened, whoever
     * made it.
     */
    private fun noteObservedState(newState: String, status: String, worked: String) {
        val previous = prefs.lastSeenState

        // First read after install: record where we came in, without
        // claiming a punch happened at this moment.
        if (previous.isBlank()) {
            prefs.lastSeenState = newState
            if (newState == "in") {
                prefs.log("INFO", "already checked in when the app started ($status)")
                logVersion++
            }
            return
        }

        if (newState == previous || newState == "unknown") return

        prefs.lastSeenState = newState
        val label = if (newState == "in") "check-in" else "check-out"
        // "elsewhere" distinguishes these from the app's own punches, which
        // log as "check-in OK". Both count as real punches for the day.
        prefs.log(
            "INFO",
            "$label seen — punched elsewhere" +
                if (worked.isNotBlank() && newState == "out") " (worked $worked)" else ""
        )
        logVersion++
    }

    /**
     * Reports a scheduled punch whose moment passed without it firing.
     *
     * A dropped alarm leaves no trace — Doze, a force stop or a powered-off
     * phone simply discard it — so silence looks exactly like success. The
     * armed due time is compared against the clock: still outstanding well
     * after it was due means the alarm never ran.
     */
    private fun noteMissedPunches() {
        val now = System.currentTimeMillis()
        var found = false

        for (action in listOf("in", "out")) {
            val due = prefs.dueAt(action)
            // Grace period: a late alarm is common and still succeeds, and
            // the receiver clears the due time when it does.
            if (due == 0L || now - due < MISSED_GRACE_MS) continue

            prefs.clearDueAt(action)
            found = true
            val stamp = java.text.SimpleDateFormat(
                "EEE d MMM, h:mm a", java.util.Locale.getDefault()
            ).format(java.util.Date(due))
            prefs.log("ERROR", "check-$action never ran — was due $stamp")
        }

        if (found) {
            logVersion++
            // Re-arm for the next occurrence: the missed one is gone, and
            // leaving nothing armed would silently end the schedule.
            PunchScheduler.schedule(host, quiet = true)
        }
    }

    fun punch(scope: CoroutineScope, action: String, onDone: (String) -> Unit) {
        if (busy) return
        busy = true

        scope.launch {
            try {
                val res = engine.punch(action, prefs.zohoUrl)
                prefs.log(
                    "INFO",
                    if (res.changed) "check-$action OK (${res.status})"
                    else "check-$action skipped — page said ${res.state} (${res.status})"
                )
                // Claim the new state before the refresh below observes it,
                // or that read would report our own punch as one made
                // elsewhere and log it twice.
                prefs.lastSeenState = res.state
                onDone(
                    if (res.changed) "Checked $action" else "Already ${res.state}"
                )
            } catch (e: Exception) {
                prefs.log("ERROR", "check-$action failed: ${e.message}")
                onDone(e.message ?: "Punch failed")
            } finally {
                busy = false
                logVersion++
                refresh(scope)
            }
        }
    }

    fun noteLogChanged() { logVersion++ }

    // ---- schedule ------------------------------------------------------------

    /**
     * The saved schedule, as an immutable snapshot.
     *
     * The editor reads this rather than Prefs directly: a plain Prefs read is
     * not observable, so the editor would keep showing whatever it captured on
     * first composition even after the schedule changed.
     */
    data class Schedule(
        val enabled: Boolean,
        val punchIn: Boolean,
        val punchOut: Boolean,
        val inTime: String,
        val outTime: String,
        val mode: String,
        val days: Set<Int>,
        val onceDate: String,
    )

    var schedule by mutableStateOf(readSchedule())
        private set

    private fun readSchedule() = Schedule(
        enabled = prefs.scheduleEnabled,
        punchIn = prefs.scheduleIn,
        punchOut = prefs.scheduleOut,
        inTime = prefs.inTime,
        outTime = prefs.outTime,
        mode = prefs.mode,
        days = prefs.days,
        onceDate = prefs.onceDate,
    )

    /** Persists a whole schedule and re-arms, so the two never disagree. */
    fun saveSchedule(s: Schedule) {
        prefs.scheduleIn = s.punchIn
        prefs.scheduleOut = s.punchOut
        prefs.inTime = s.inTime
        prefs.outTime = s.outTime
        prefs.mode = s.mode
        prefs.days = s.days
        prefs.onceDate = s.onceDate
        prefs.scheduleEnabled = s.enabled
        schedule = readSchedule()
        if (s.enabled) PunchScheduler.schedule(host) else PunchScheduler.cancel(host)
        scheduleVersion++
        logVersion++
    }

    /** Dates the schedule will skip, soonest first. */
    var skipDates by mutableStateOf(prefs.skipDates.toList().sorted())
        private set

    fun addSkipDate(date: String) {
        prefs.skipDates = prefs.skipDates + date
        prefs.log("INFO", "skipping $date")
        skipDates = prefs.skipDates.toList().sorted()
        applySchedule()
    }

    fun removeSkipDate(date: String) {
        prefs.skipDates = prefs.skipDates - date
        prefs.log("INFO", "no longer skipping $date")
        skipDates = prefs.skipDates.toList().sorted()
        applySchedule()
    }

    /**
     * Checks the schedule can actually run, without punching.
     *
     * Loads the page and reads the status the same way a scheduled punch
     * would, so a broken session or URL is found now rather than at the
     * moment it matters. Deliberately never clicks.
     */
    fun testRun(scope: CoroutineScope, onResult: (String) -> Unit) {
        if (busy) return
        busy = true

        scope.launch {
            try {
                if (!PunchScheduler.canScheduleExact(host)) {
                    onResult("Exact alarms are not permitted — punches will not fire.")
                    return@launch
                }
                val s = engine.readStatus(prefs.zohoUrl)
                prefs.log("INFO", "test run OK — page reachable, status ${s.state}")
                onResult("Ready. Signed in as ${s.name.ifBlank { "?" }}, currently ${s.state}.")
            } catch (e: ZohoEngine.SessionExpired) {
                prefs.log("ERROR", "test run failed — not signed in")
                onResult("Not signed in. Scheduled punches would fail.")
            } catch (e: Exception) {
                prefs.log("ERROR", "test run failed: ${e.message}")
                onResult("Could not reach Zoho: ${e.message ?: "unknown error"}")
            } finally {
                busy = false
                logVersion++
            }
        }
    }

    fun applySchedule() {
        PunchScheduler.schedule(host)
        schedule = readSchedule()
        scheduleVersion++
        logVersion++
    }

    fun cancelSchedule() {
        prefs.scheduleEnabled = false
        PunchScheduler.cancel(host)
        prefs.log("INFO", "schedule removed")
        schedule = readSchedule()
        scheduleVersion++
        logVersion++
    }

}
