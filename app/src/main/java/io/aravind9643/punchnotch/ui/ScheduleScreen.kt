package io.aravind9643.punchnotch.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.core.ui.components.SwitchRow
import io.aravind9643.punchnotch.PunchScheduler
import kotlinx.coroutines.CoroutineScope
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.TextStyle

/** The edits in progress, held above the screen so the save bar can see them. */
class ScheduleDraft(private val app: AppState) {
    var value by mutableStateOf(app.schedule)
    val dirty get() = value.copy(enabled = app.schedule.enabled) != app.schedule
    val problem get() = problemWith(value)
    fun reset() { value = app.schedule }

    /** Saves and arms, or explains why it can't. Returns true when saved. */
    fun save(context: Context, enabled: Boolean, onMessage: (String) -> Unit): Boolean {
        problem?.let { if (enabled) { onMessage(it); return false } }
        if (enabled && !PunchScheduler.canScheduleExact(context)) {
            onMessage("Allow alarms for PunchNotch, then try again")
            openExactAlarmSettings(context)
            return false
        }
        app.saveSchedule(value.copy(enabled = enabled))
        reset()
        return true
    }
}

@Composable
fun ScheduleScreen(
    app: AppState,
    draft: ScheduleDraft,
    scope: CoroutineScope,
    onEnabled: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s = draft.value
    val on = app.schedule.enabled

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
            SwitchRow(
                Icons.Rounded.Alarm,
                if (on) "Schedule is on" else "Schedule is off",
                on, 0, if (on) 2 else 1,
                subtitle = describe(app.schedule.takeIf { on } ?: s, Local24Hour.current),
            ) { wanted ->
                if (!wanted) {
                    app.cancelSchedule()
                    onMessage("Schedule off. Your times are kept.")
                } else if (draft.save(context, true, onMessage)) {
                    onEnabled()
                    onMessage("Schedule on")
                }
            }
            if (on) ActionRow(
                Icons.Rounded.PlayArrow, if (app.busy) "Checking…" else "Check it works, without punching", 1, 2,
                enabled = !app.busy,
            ) { app.testRun(scope, onMessage) }
        }

        if (on && batteryLimited(context)) Notice(
            "Android may hold back your punches",
            "Battery saving can delay or stop alarms. Set PunchNotch to unrestricted to make them more reliable.",
            Icons.Rounded.BatteryAlert,
            action = "Open battery settings",
            onAction = { openBatterySettings(context) },
        )

        SectionLabel("Punches")
        Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
            Segment(0, 2) {
                PunchRow("Check in", s.punchIn, s.inTime, { draft.value = s.copy(punchIn = it) }) {
                    draft.value = s.copy(inTime = it)
                }
            }
            Segment(1, 2) { PunchRow("Check out", s.punchOut, s.outTime, { draft.value = s.copy(punchOut = it) }) {
                draft.value = s.copy(outTime = it)
            } }
            AnimatedVisibility(s.punchIn && s.punchOut && s.outTime < s.inTime) {
                Text(
                    "Check-out is earlier than check-in, so it runs on its own day. For a night shift, include the morning you finish.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
                )
            }
        }

        SectionLabel("Repeat")
        Panel {
            Column(Modifier.padding(18.dp)) {
                Choice(
                    listOf("days" to "Days", "weekdays" to "Mon–Fri", "daily" to "Daily", "once" to "Once"),
                    s.mode, { draft.value = s.copy(mode = it) },
                )
                AnimatedVisibility(s.mode == "days") { DayPicker(s.days) { draft.value = s.copy(days = it) } }
                AnimatedVisibility(s.mode == "once") {
                    DateButton(
                        if (s.onceDate.isBlank()) "Pick a date" else dayLabel(s.onceDate),
                        Modifier.fillMaxWidth().padding(top = 16.dp),
                    ) { draft.value = s.copy(onceDate = it) }
                }
            }
        }

        SectionLabel("Days off")
        Panel {
            if (app.skipDates.isEmpty()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.EventBusy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "On leave? Add the date and the schedule skips it, then carries on.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 14.dp),
                    )
                }
            }
            for (date in app.skipDates) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(dayLabel(date), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { app.removeSkipDate(date) }) {
                        Icon(Icons.Rounded.Close, "Remove ${dayLabel(date)}")
                    }
                }
                HorizontalDivider(Modifier.padding(start = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(
                Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp, top = if (app.skipDates.isEmpty()) 0.dp else 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                fun skip(date: String) {
                    if (date in app.skipDates) onMessage("${dayLabel(date)} is already a day off")
                    else app.addSkipDate(date)
                }
                FilledTonalButton(
                    onClick = { skip(today().plusDays(1).toString()) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Tomorrow") }
                DateButton("Pick a date", Modifier.weight(1f), ::skip)
            }
        }
    }
}

/** Shown over the navigation bar while there are unsaved edits. */
@Composable
fun SaveBar(app: AppState, draft: ScheduleDraft, onMessage: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                draft.problem ?: describe(draft.value, Local24Hour.current),
                style = MaterialTheme.typography.bodyMedium,
                color = if (draft.problem != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = draft::reset, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Discard") }
                Button(
                    onClick = {
                        if (draft.save(context, app.schedule.enabled, onMessage)) onMessage("Schedule saved")
                    },
                    enabled = draft.problem == null,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Save changes") }
            }
        }
    }
}

@Composable
private fun PunchRow(
    label: String, on: Boolean, time: String, onToggle: (Boolean) -> Unit, onTime: (String) -> Unit,
) {
    val h24 = Local24Hour.current
    var picking by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (on) {
                TextButton(
                    onClick = { picking = true },
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.describedAs("$label time, ${timeLabel(time, h24)}. Change"),
                ) { Text(timeLabel(time, h24), style = MaterialTheme.typography.headlineMedium) }
            } else {
                Text(
                    "You do it yourself",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(),
                )
            }
        }
        Switch(on, onToggle, Modifier.describedAs("Schedule $label"))
    }
    if (picking) TimeDialog(label, time, { picking = false }) { picking = false; onTime(it) }
}

@Composable
private fun DayPicker(selected: Set<Int>, onChange: (Set<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (d in weekOf(today()).map { it.dayOfWeek.calendarDay() }) {
            val on = d in selected
            Surface(
                shape = CircleShape,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .toggleable(on, role = Role.Checkbox) { onChange(if (on) selected - d else selected + d) }
                    .describedAs(dayName(d, TextStyle.FULL)),
            ) {
                Text(
                    dayName(d, TextStyle.NARROW),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.heightIn(min = 44.dp).wrapContentHeight(),
                )
            }
        }
    }
}

@Composable
private fun TimeDialog(label: String, time: String, onDismiss: () -> Unit, onPicked: (String) -> Unit) {
    val m = minutesOf(time) ?: 540
    val state = rememberTimePickerState(m / 60, m % 60, Local24Hour.current)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$label at") },
        text = { TimePicker(state) },
        confirmButton = {
            TextButton(onClick = { onPicked("%02d:%02d".format(state.hour, state.minute)) }) { Text("Set time") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DateButton(label: String, modifier: Modifier = Modifier, onPicked: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilledTonalButton(onClick = { open = true }, modifier = modifier.heightIn(min = 48.dp)) { Text(label) }
    if (!open) return
    // The picker works in UTC midnights, whatever the phone's zone.
    val first = today().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= first
            override fun isSelectableYear(year: Int) = year >= today().year
        },
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    open = false
                    state.selectedDateMillis?.let {
                        onPicked(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                },
            ) { Text("Choose date") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    ) { DatePicker(state) }
}

// ---- system settings ----------------------------------------------------------

fun batteryLimited(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)
        ?.isIgnoringBatteryOptimizations(context.packageName) == false

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
    }
}

fun openBatterySettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }.onFailure {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }
}
