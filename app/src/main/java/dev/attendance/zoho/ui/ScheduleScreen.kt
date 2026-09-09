package dev.attendance.zoho.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.attendance.zoho.PunchScheduler
import kotlinx.coroutines.CoroutineScope
import java.util.Calendar

private val DAY_NAMES = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val DAY_FULL = listOf(
    "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday",
)

@Composable
fun ScheduleScreen(
    app: AppState,
    host: Activity,
    scope: CoroutineScope,
    onMessage: (String) -> Unit,
) {
    val saved = app.schedule

    // The editor is re-seeded whenever the saved schedule changes, so it can
    // never drift from what is actually armed.
    var draft by remember(saved) { mutableStateOf(saved) }
    var showRemove by remember { mutableStateOf(false) }

    val days = PunchScheduler.daysForMode(draft.mode, draft.days)

    fun unreachable(time: String) = PunchScheduler.nextTrigger(
        time, days, mode = draft.mode, onceDate = draft.onceDate,
    ) == null

    // Overnight shifts are legitimate, so out-before-in is only a problem
    // when it would land on the same calendar day.
    val problem: String? = when {
        !draft.punchIn && !draft.punchOut -> "Pick at least one punch."
        draft.mode == "days" && draft.days.isEmpty() -> "Pick at least one day."
        draft.mode == "once" && draft.onceDate.isBlank() -> "Pick a date."
        draft.punchIn && draft.punchOut && draft.outTime == draft.inTime ->
            "Check-in and check-out cannot be at the same time."
        draft.mode == "once" && draft.punchIn && unreachable(draft.inTime) ->
            "That check-in time has already passed."
        draft.mode == "once" && draft.punchOut && unreachable(draft.outTime) ->
            "That check-out time has already passed."
        else -> null
    }

    val dirty = draft != saved

    // fillMaxWidth on the column: without it each Card sizes to its own
    // content, so the short ones end up narrower than the rest.
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {

        // ---- current
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                SectionLabel("Current schedule")
                CurrentSchedule(app)

                if (saved.enabled) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        // Confirms the session and URL still work, without
                        // recording a punch.
                        OutlinedButton(
                            onClick = { app.testRun(scope) { onMessage(it) } },
                            enabled = !app.busy,
                            modifier = Modifier.weight(1f),
                        ) { Text(if (app.busy) "Testing…" else "Test now") }
                        OutlinedButton(
                            onClick = { showRemove = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                        ) { Text("Turn off") }
                    }
                }
            }
        }

        // ---- which punches
        Card(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                SectionLabel("What to schedule")
                Spacer(Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PunchChoice("Check in", draft.punchIn, Modifier.weight(1f)) {
                        if (draft.punchIn && !draft.punchOut) {
                            onMessage("Pick at least one punch.")
                        } else {
                            draft = draft.copy(punchIn = !draft.punchIn)
                        }
                    }
                    PunchChoice("Check out", draft.punchOut, Modifier.weight(1f)) {
                        if (draft.punchOut && !draft.punchIn) {
                            onMessage("Pick at least one punch.")
                        } else {
                            draft = draft.copy(punchOut = !draft.punchOut)
                        }
                    }
                }
            }
        }

        // ---- when
        Card(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val options = listOf(
                        "days" to "Days",
                        "weekdays" to "Mon–Fri",
                        "daily" to "Daily",
                        "once" to "Once",
                    )
                    options.forEachIndexed { i, (value, label) ->
                        SegmentedButton(
                            selected = draft.mode == value,
                            onClick = { draft = draft.copy(mode = value) },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            // The default check icon steals room from short
                            // labels; the fill already shows selection.
                            icon = {},
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                AnimatedVisibility(draft.mode == "days") {
                    Column(Modifier.padding(top = 16.dp)) {
                        FieldLabel("Days")
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (i in 1..7) {
                                DayChip(
                                    label = DAY_NAMES[i - 1].take(2),
                                    full = DAY_FULL[i - 1],
                                    selected = draft.days.contains(i),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    draft = draft.copy(
                                        days = if (draft.days.contains(i)) draft.days - i
                                               else draft.days + i
                                    )
                                }
                            }
                        }
                        // The chips already show which days are picked, so only
                        // the empty case needs saying.
                        AnimatedVisibility(draft.days.isEmpty()) {
                            Text(
                                "Pick at least one day.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusColors.warnColor(),
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(draft.mode == "once") {
                    Column(Modifier.padding(top = 16.dp)) {
                        FieldLabel("Date")
                        OutlinedButton(
                            onClick = {
                                pickDate(host) { draft = draft.copy(onceDate = it) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (draft.onceDate.isBlank()) "Pick a date"
                                else prettyDate(draft.onceDate)
                            )
                        }
                    }
                }

                // A time field appears only for a punch that is armed.
                AnimatedVisibility(draft.punchIn) {
                    TimeField("Check-in time", draft.inTime, host) {
                        draft = draft.copy(inTime = it)
                    }
                }
                AnimatedVisibility(draft.punchOut) {
                    TimeField("Check-out time", draft.outTime, host) {
                        draft = draft.copy(outTime = it)
                    }
                }

                // Overnight is allowed, but say so, since it is easy to set by
                // accident and means the punches land on different days.
                AnimatedVisibility(
                    draft.punchIn && draft.punchOut && draft.outTime < draft.inTime
                ) {
                    Text(
                        "Check-out is earlier in the day than check-in, so it " +
                            "will fire the following morning.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusColors.warnColor(),
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }

                Spacer(Modifier.height(18.dp))
                PreviewPanel(problem, draft)
            }
        }

        // ---- skip days
        // Leave and holidays, without disarming the whole schedule: turning it
        // off risks forgetting to turn it back on.
        Card(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                SectionLabel("Days off")
                Text(
                    "Skip a date without turning the schedule off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val tomorrow = remember { dayOffset(1) }
                    OutlinedButton(
                        onClick = {
                            if (app.skipDates.contains(tomorrow)) {
                                onMessage("Tomorrow is already skipped.")
                            } else {
                                app.addSkipDate(tomorrow)
                                onMessage("Skipping tomorrow.")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Skip tomorrow") }
                    OutlinedButton(
                        onClick = {
                            pickDate(host) { picked ->
                                if (app.skipDates.contains(picked)) {
                                    onMessage("That date is already skipped.")
                                } else {
                                    app.addSkipDate(picked)
                                    onMessage("Skipping ${prettyDate(picked)}.")
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Pick a date") }
                }

                if (app.skipDates.isEmpty()) {
                    Text(
                        "No days skipped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                } else {
                    Spacer(Modifier.height(12.dp))
                    for (date in app.skipDates) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                relativeDate(date),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = {
                                app.removeSkipDate(date)
                                onMessage("Skip removed.")
                            }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Stop skipping $date",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- save
        // A single commit point: saving is what arms the schedule, so there is
        // no separate switch that could disagree with what is on screen.
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                if (!PunchScheduler.canScheduleExact(host)) {
                    onMessage("Exact alarm permission is needed.")
                    promptExactAlarm(host)
                    return@Button
                }
                app.saveSchedule(draft.copy(enabled = true))
                onMessage(
                    if (saved.enabled) "Schedule updated." else "Schedule turned on."
                )
            },
            enabled = problem == null && (dirty || !saved.enabled),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    problem != null -> "Fix the problem above"
                    !saved.enabled -> "Turn on this schedule"
                    dirty -> "Save changes"
                    else -> "Saved"
                }
            )
        }

        AnimatedVisibility(dirty && problem == null && saved.enabled) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                TextButton(onClick = { draft = saved }) {
                    Text("Discard changes")
                }
            }
        }
    }

    if (showRemove) {
        AlertDialog(
            onDismissRequest = { showRemove = false },
            title = { Text("Turn off scheduled punches?") },
            text = {
                Text(
                    "Nothing will be punched automatically until you turn it " +
                        "back on. Your times are kept."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRemove = false
                    app.cancelSchedule()
                    onMessage("Scheduled punches turned off.")
                }) { Text("Turn off") }
            },
            dismissButton = {
                TextButton(onClick = { showRemove = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CurrentSchedule(app: AppState) {
    val s = app.schedule

    if (!s.enabled) {
        Text(
            "Scheduled punches are off.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Set your times below, then turn them on.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        return
    }

    Text(
        "On",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = StatusColors.inColor(),
    )

    val days = PunchScheduler.daysForMode(s.mode, s.days)
    val skip = app.skipDates.toSet()
    for ((label, on, time) in listOf(
        Triple("Check in", s.punchIn, s.inTime),
        Triple("Check out", s.punchOut, s.outTime),
    )) {
        // nextUnskipped, so the time shown is the one that will really fire.
        val at = if (on) PunchScheduler.nextUnskipped(
            time, days, s.mode, s.onceDate, skip
        ) else null

        val (value, tint) = when {
            !on -> "Manual" to MaterialTheme.colorScheme.onSurfaceVariant
            at == null -> "won't fire" to StatusColors.warnColor()
            else -> friendly(at) to MaterialTheme.colorScheme.onSurface
        }

        Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = if (on) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
            )
        }
    }
}

@Composable
private fun PunchChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        },
        leadingIcon = if (selected) {
            { Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp)) }
        } else null,
        modifier = modifier.semantics {
            contentDescription =
                if (selected) "$label is scheduled" else "$label is manual"
        },
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
private fun DayChip(
    label: String,
    full: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
        // The visible label is abbreviated to fit seven across.
        modifier = modifier.semantics {
            contentDescription = if (selected) "$full selected" else full
        },
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        )
    }
}

@Composable
private fun TimeField(
    label: String,
    value: String,
    host: Activity,
    onChange: (String) -> Unit,
) {
    Column(Modifier.padding(top = 16.dp)) {
        FieldLabel(label)
        OutlinedButton(
            onClick = { pickTime(host, value, onChange) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(to12h(value), style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
fun Stepper(value: String, onStep: (Int) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(onClick = { onStep(-1) }) {
            Icon(Icons.Default.Remove, contentDescription = "Decrease")
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(onClick = { onStep(+1) }) {
            Icon(Icons.Default.Add, contentDescription = "Increase")
        }
    }
}

@Composable
private fun PreviewPanel(problem: String?, s: AppState.Schedule) {
    val ok = problem == null
    val colour = if (ok) StatusColors.inColor() else StatusColors.warnColor()

    val whenText = when (s.mode) {
        "daily" -> "Every day"
        "weekdays" -> "Monday to Friday"
        "once" -> if (s.onceDate.isBlank()) "Once — pick a date"
                  else "Once on ${prettyDate(s.onceDate)}"
        else -> {
            val picked = (1..7).filter { s.days.contains(it) }
            when {
                picked.isEmpty() -> "No days selected"
                picked.size == 7 -> "Every day"
                else -> "Every ${picked.joinToString(", ") { DAY_NAMES[it - 1] }}"
            }
        }
    }

    val what = when {
        s.punchIn && s.punchOut ->
            "Check in ${to12h(s.inTime)} → out ${to12h(s.outTime)}"
        s.punchIn -> "Check in only, ${to12h(s.inTime)}"
        s.punchOut -> "Check out only, ${to12h(s.outTime)}"
        else -> "Nothing selected"
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colour.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp)) {
            Icon(
                if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = if (ok) "Valid" else "Problem",
                tint = colour,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "$what\n$whenText",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    problem ?: when {
                        s.punchIn && !s.punchOut -> "You will check out manually."
                        s.punchOut && !s.punchIn -> "You will check in manually."
                        else -> "Fires at the exact time."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else colour,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

// ---- helpers ----------------------------------------------------------------

/** yyyy-MM-dd for today plus [days]. */
fun dayOffset(days: Int): String {
    val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
    return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(c.time)
}

/** "Tomorrow · Thu 10 Sep 2026", so a bare date is never ambiguous. */
fun relativeDate(iso: String): String {
    val label = when (iso) {
        dayOffset(0) -> "Today"
        dayOffset(1) -> "Tomorrow"
        else -> null
    }
    return if (label != null) "$label · ${prettyDate(iso)}" else prettyDate(iso)
}

/** "2026-09-09" -> "Wed 9 Sep 2026", matching the rest of the app. */
fun prettyDate(iso: String): String = runCatching {
    val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(iso)!!
    java.text.SimpleDateFormat("EEE d MMM yyyy", java.util.Locale.getDefault()).format(d)
}.getOrDefault(iso)

fun to12h(hhmm: String): String {
    val p = hhmm.split(":").mapNotNull { it.toIntOrNull() }
    if (p.size != 2) return hhmm
    val ap = if (p[0] >= 12) "PM" else "AM"
    val h = if (p[0] % 12 == 0) 12 else p[0] % 12
    return "$h:${"%02d".format(p[1])} $ap"
}

private fun pickTime(host: Activity, current: String, onPicked: (String) -> Unit) {
    val p = current.split(":").mapNotNull { it.toIntOrNull() }
    TimePickerDialog(
        host,
        { _, h, m -> onPicked("%02d:%02d".format(h, m)) },
        p.getOrNull(0) ?: 9, p.getOrNull(1) ?: 0, false
    ).show()
}

private fun pickDate(host: Activity, onPicked: (String) -> Unit) {
    val c = Calendar.getInstance()
    DatePickerDialog(
        host,
        { _, y, mo, d -> onPicked("%04d-%02d-%02d".format(y, mo + 1, d)) },
        c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
    ).apply { datePicker.minDate = System.currentTimeMillis() }.show()
}

fun promptExactAlarm(host: Activity) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        host.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
    }
}

fun openBatterySettings(host: Activity) {
    try {
        host.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (e: Exception) {
        host.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:${host.packageName}")
        })
    }
}
