package io.aravind9643.punchnotch

import io.aravind9643.punchnotch.util.Clock
import io.aravind9643.punchnotch.data.local.History
import io.aravind9643.punchnotch.data.prefs.Prefs
import io.aravind9643.punchnotch.service.PunchScheduler
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.util.dateOf
import io.aravind9643.punchnotch.util.timeLabel
import io.aravind9643.punchnotch.util.duration
import io.aravind9643.punchnotch.util.dayLabel
import io.aravind9643.punchnotch.util.weekOf
import io.aravind9643.punchnotch.feature.schedule.describe
import io.aravind9643.punchnotch.feature.schedule.problemWith
import io.aravind9643.punchnotch.data.model.Kind
import io.aravind9643.punchnotch.data.model.parseEntry
import io.aravind9643.punchnotch.feature.history.components.headline
import android.app.AlarmManager
import android.content.Context
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class LogicTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val history get() = History(context)

    @Before fun start() = setNow("2026-09-17T15:57:18")
    @After fun stop() { Clock.source = System::currentTimeMillis }

    @Test fun `first read while in places check-in by worked time`() {
        history.record("in", "02:30:00", dateAt("2026-09-17T12:00:00"))
        assertEquals("09:30", history.day("2026-09-17")!!.firstIn)
    }

    @Test fun `check-in is never placed before midnight`() {
        history.record("in", "03:00:00", dateAt("2026-09-17T01:00:00"))
        assertEquals("00:00", history.day("2026-09-17")!!.firstIn)
    }

    @Test fun `later reads while out keep the check-out time`() {
        history.record("in", "00:00:00", dateAt("2026-09-17T09:00:00"))
        history.record("out", "09:00:00", dateAt("2026-09-17T18:00:00"))
        history.record("out", "09:00:00", dateAt("2026-09-17T22:00:00"))
        assertEquals("18:00", history.day("2026-09-17")!!.lastOut)
    }

    @Test fun `a day off leaves no row`() {
        history.record("out", "00:00:00")
        assertTrue(history.days().isEmpty())
    }

    @Test fun `going back in and out moves the check-out`() {
        history.record("in", "00:00:00", dateAt("2026-09-17T09:00:00"))
        history.record("out", "04:00:00", dateAt("2026-09-17T13:00:00"))
        history.record("in", "04:00:00", dateAt("2026-09-17T14:00:00"))
        history.record("out", "08:00:00", dateAt("2026-09-17T18:00:00"))
        val day = history.day("2026-09-17")!!
        assertEquals("09:00" to "18:00", day.firstIn to day.lastOut)
        assertEquals(8 * 3600, day.workedSeconds)
    }

    @Test fun `tomorrow is still tomorrow across new year`() {
        val eve = LocalDate.parse("2026-12-31")
        assertEquals("Tomorrow", dayLabel(eve.plusDays(1), eve))
        assertEquals("Yesterday", dayLabel(eve, eve.plusDays(1)))
        assertEquals("Mon 4 Jan 2027", dayLabel(LocalDate.parse("2027-01-04"), eve))
    }

    @Test fun `times follow the clock setting`() {
        assertEquals("12:05 AM", timeLabel("00:05", false))
        assertEquals("12:00 PM", timeLabel("12:00", false))
        assertEquals("20:21", timeLabel("20:21", true))
        assertEquals("6h 05m", duration(6 * 3600 + 300))
    }

    @Test fun `weeks start where the locale says`() {
        val d = LocalDate.parse("2026-09-17")
        assertEquals("2026-09-14", weekOf(d, Locale.UK).first().toString())
        assertEquals("2026-09-13", weekOf(d, Locale.US).first().toString())
    }

    private fun schedule(
        punchIn: Boolean = true, punchOut: Boolean = true, mode: String = "weekdays",
        days: Set<Int> = emptySet(), once: String = "",
    ) = AppState.Schedule(true, punchIn, punchOut, "09:15", "18:30", mode, days, once)

    @Test fun `schedules read as sentences`() {
        assertEquals("Checks in at 9:15 AM and out at 6:30 PM, Monday to Friday.", describe(schedule(), false))
        assertEquals("Checks out at 18:30, every day.", describe(schedule(punchIn = false, mode = "daily"), true))
        assertEquals(
            "Checks in at 9:15 AM, once, tomorrow.",
            describe(schedule(punchOut = false, mode = "once", once = "2026-09-18"), false),
        )
    }

    @Test fun `impossible schedules are explained`() {
        assertNull(problemWith(schedule()))
        assertNotNull(problemWith(schedule(punchIn = false, punchOut = false)))
        assertNotNull(problemWith(schedule(mode = "days")))
        assertNotNull(problemWith(schedule(mode = "once", once = "2026-09-17")))
    }

    @Test fun `next punch skips days off and weekends`() {
        // Friday the 18th is skipped, so Monday the 21st is next.
        val next = PunchScheduler.nextUnskipped("09:15", setOf(2, 3, 4, 5, 6), "weekdays", "", setOf("2026-09-18"))!!
        assertEquals("2026-09-21", dateOf(next.timeInMillis).toString())
    }

    @Test fun `saving arms only the chosen punch, and off disarms it`() {
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val app = AppState(context, FakeZoho())
        app.saveSchedule(schedule(punchIn = false))
        assertEquals(1, alarms.scheduledAlarms.size)
        assertEquals(millis("2026-09-17T18:30:00"), alarms.scheduledAlarms[0].triggerAtMs)
        app.cancelSchedule()
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test fun `log lines read in plain words`() {
        fun h(line: String) = headline(parseEntry("[09-17 09:15:34] $line"))
        assertEquals("Checked in" to "By PunchNotch", h("INFO check-in OK (Office In)"))
        assertEquals("Checked out" to "Punched outside the app", h("INFO check-out seen — punched elsewhere"))
        assertEquals("Check-out didn't run" to "It was due Thu", h("ERROR check-out never ran — was due Thu"))
        assertEquals(Kind.SKIPPED, parseEntry("[09-17 09:15:34] INFO check-in skipped — already in").kind)
        assertEquals(Kind.ROUTINE, parseEntry("[09-17 09:15:34] INFO skipping 2026-09-25").kind)
    }

    @Test fun `location input is validated`() {
        val p = Prefs(context)
        assertNull(p.geolocationProblem(""))
        assertNull(p.geolocationProblem("17.38, 78.48"))
        assertNotNull(p.geolocationProblem("91,0"))
        assertNotNull(p.geolocationProblem("here"))
    }
}
