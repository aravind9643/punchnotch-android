package io.aravind9643.punchnotch.feature.today

import io.aravind9643.core.format.formatRelativeTime
import io.aravind9643.core.ui.components.NoticeCard
import io.aravind9643.core.ui.components.NoticeTone
import io.aravind9643.core.ui.motion.arrive
import io.aravind9643.core.update.UpdateCard
import io.aravind9643.punchnotch.ui.describedAs
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.data.model.parseEntry
import io.aravind9643.punchnotch.feature.history.WeekData
import io.aravind9643.punchnotch.service.PunchScheduler
import io.aravind9643.punchnotch.ui.DayRail
import io.aravind9643.punchnotch.ui.Local24Hour
import io.aravind9643.punchnotch.ui.NotchedShape
import io.aravind9643.punchnotch.ui.Panel
import io.aravind9643.punchnotch.feature.history.components.WeekChart
import io.aravind9643.punchnotch.ui.extraColors
import io.aravind9643.punchnotch.ui.rememberNow
import io.aravind9643.punchnotch.ui.spanOf
import io.aravind9643.punchnotch.util.duration
import io.aravind9643.punchnotch.util.timeLabel
import io.aravind9643.punchnotch.util.today
import io.aravind9643.punchnotch.util.whenLabel
import kotlinx.coroutines.CoroutineScope

@Composable
fun TodayScreen(
    app: AppState,
    scope: CoroutineScope,
    onSignIn: () -> Unit,
    onPunch: (String) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        app.updater?.let { updater -> UpdateCard(updater, updater.state.collectAsState().value) }
        MissedPunch(app)
        Box(Modifier.arrive(0)) { TodayCard(app, onSignIn, onPunch) { app.refresh(scope) } }
        Box(Modifier.arrive(1)) { NextUp(app, onOpenSchedule) }
        Box(Modifier.arrive(2)) { ThisWeek(app, onOpenHistory) }
    }
}

/** Am I in or out, for how long, and the one button that changes it. */
@Composable
private fun TodayCard(app: AppState, onSignIn: () -> Unit, onPunch: (String) -> Unit, onRefresh: () -> Unit) {
    val extra = extraColors()
    val colors = MaterialTheme.colorScheme
    val h24 = Local24Hour.current
    val now = rememberNow()

    val running = app.state == "in"
    val known = app.state != "unknown"
    val day = remember(app.historyVersion) { app.history.day(today().toString()) }
    val span = spanOf(day, running)

    val paper by animateColorAsState(if (running) extra.hero else colors.surfaceContainerLowest, label = "paper")
    val ink = if (running) extra.onHero else colors.onSurface
    val muted = if (running) extra.onHeroMuted else colors.onSurfaceVariant

    // The card gets its notch once the day has been punched.
    val shape = if (running || span != null) NotchedShape(28.dp, 17.dp, 46.dp) else MaterialTheme.shapes.extraLarge

    Surface(shape = shape, color = paper, contentColor = ink, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 14.dp)) {
            Text(
                when {
                    running -> "Checked in"
                    known -> "Checked out"
                    app.busy -> "Checking with Zoho"
                    app.needsSignIn -> "Signed out"
                    else -> "Status unknown"
                },
                style = MaterialTheme.typography.headlineLargeEmphasized,
                modifier = Modifier.padding(end = 28.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                when {
                    app.error != null -> app.error!!
                    running && day?.firstIn != null -> "Since ${timeLabel(day.firstIn, h24)}"
                    known && day?.lastOut != null -> "Since ${timeLabel(day.lastOut, h24)}"
                    known && (app.workedSeconds <= 0) -> "Nothing worked yet today"
                    known -> "Done for now"
                    else -> "Your status appears here in a moment."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
                modifier = Modifier.padding(end = 28.dp),
            )

            if (known) {
                Spacer(Modifier.height(20.dp))
                Worked(app.workedNow(now), app.showSeconds, muted)
                Spacer(Modifier.height(18.dp))
                DayRail(
                    span, running, ink = if (running) ink else colors.primary,
                    paper = paper, muted = muted,
                )
            }

            Spacer(Modifier.height(22.dp))
            val buttonColors = if (running)
                ButtonDefaults.buttonColors(
                    containerColor = extra.onHero, contentColor = extra.hero,
                    disabledContainerColor = extra.onHero.copy(alpha = 0.3f),
                    disabledContentColor = extra.onHero,
                )
            else ButtonDefaults.buttonColors()

            Button(
                onClick = {
                    when {
                        app.needsSignIn -> onSignIn()
                        running -> onPunch("out")
                        known -> onPunch("in")
                        else -> onRefresh()
                    }
                },
                enabled = !app.busy,
                colors = buttonColors,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(bottom = if (app.busy || known) 0.dp else 8.dp).heightIn(min = 60.dp),
            ) {
                Text(
                    when {
                        app.punching != null -> if (app.punching == "in") "Checking in…" else "Checking out…"
                        running -> "Check out"
                        known -> "Check in"
                        app.busy -> "One moment…"
                        app.needsSignIn -> "Sign in to Zoho"
                        else -> "Try again"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            if (app.busy || known) Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (app.busy) {
                    LinearProgressIndicator(
                        color = if (running) ink else colors.primary,
                        trackColor = ink.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (known) {
                    Text(
                        "${app.statusText} on Zoho, read ${formatRelativeTime(app.readAt, now)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, "Read status again", tint = muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun Worked(seconds: Int?, showSeconds: Boolean, muted: androidx.compose.ui.graphics.Color) {
    val s = seconds ?: 0
    val spoken = if (seconds == null) "Worked time unknown" else "${s / 3600} hours ${s % 3600 / 60} minutes worked today"
    Row(Modifier.describedAs(spoken)) {
        Text(
            if (seconds == null) "–:––" else "%d:%02d".format(s / 3600, s % 3600 / 60),
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.alignByBaseline(),
        )
        if (showSeconds && seconds != null) {
            Text(
                ":%02d".format(s % 60),
                style = MaterialTheme.typography.headlineMedium,
                color = muted,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Text(
            "worked",
            style = MaterialTheme.typography.bodyLarge,
            color = muted,
            modifier = Modifier.alignByBaseline().padding(start = 10.dp),
        )
    }
}

/** A dropped alarm needs acting on, so it sits above everything else. */
@Composable
private fun MissedPunch(app: AppState) {
    val missed = remember(app.logVersion) {
        app.prefs.logLines().map(::parseEntry).filter { it.isToday && "never ran" in it.message }
    }
    if (missed.isEmpty()) return
    NoticeCard(
        Icons.Rounded.AlarmOff,
        if (missed.size == 1) "A scheduled punch didn't run" else "${missed.size} scheduled punches didn't run",
        "Android stopped the alarm. Check that your status below is right, and punch now if it isn't.",
        tone = NoticeTone.Error,
    )
}

@Composable
private fun NextUp(app: AppState, onOpen: () -> Unit) {
    val s = app.schedule
    val h24 = Local24Hour.current
    val next = remember(app.scheduleVersion, app.logVersion) { nextPunches(app) }

    Panel(Modifier.clickable(onClickLabel = "Open schedule", onClick = onOpen)) {
        Column(Modifier.padding(18.dp)) {
            Text("Next scheduled", style = MaterialTheme.typography.titleMediumEmphasized)
            if (!s.enabled) {
                Text(
                    "Off. Set a time and PunchNotch can punch for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            for ((action, at) in next) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(
                        if (action == "in") "Check in" else "Check out",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        at?.let { whenLabel(it, h24) } ?: "No date left",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

/** The armed punches with when each will fire, soonest first. */
fun nextPunches(app: AppState): List<Pair<String, java.util.Calendar?>> {
    val s = app.schedule
    if (!s.enabled) return emptyList()
    val days = PunchScheduler.daysForMode(s.mode, s.days)
    val skip = app.skipDates.toSet()
    return listOfNotNull(
        ("in" to s.inTime).takeIf { s.punchIn },
        ("out" to s.outTime).takeIf { s.punchOut },
    ).map { (action, time) ->
        action to PunchScheduler.nextUnskipped(time, days, s.mode, s.onceDate, skip)
    }.sortedBy { it.second?.timeInMillis ?: Long.MAX_VALUE }
}

@Composable
private fun ThisWeek(app: AppState, onOpen: () -> Unit) {
    val week = remember(app.historyVersion) { WeekData.of(app, today()) }
    if (week.total == 0) return
    Panel(Modifier.clickable(onClickLabel = "Open history", onClick = onOpen)) {
        Column(Modifier.padding(18.dp)) {
            Row {
                Text("This week", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
                Text(duration(week.total), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(14.dp))
            WeekChart(week, height = 96.dp)
        }
    }
}
