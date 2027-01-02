package io.aravind9643.punchnotch.feature.history

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.SearchBox
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.core.ui.motion.PageSwitch
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.data.model.Kind
import io.aravind9643.punchnotch.data.model.parseEntry
import io.aravind9643.punchnotch.data.prefs.Prefs
import io.aravind9643.punchnotch.feature.history.components.EntryRow
import io.aravind9643.punchnotch.feature.history.components.headline
import io.aravind9643.punchnotch.ui.Choice
import io.aravind9643.punchnotch.ui.Local24Hour
import io.aravind9643.punchnotch.ui.Panel
import io.aravind9643.punchnotch.ui.Segment
import io.aravind9643.punchnotch.ui.SegmentGap
import io.aravind9643.punchnotch.feature.history.components.WeekChart
import io.aravind9643.punchnotch.util.dayLabel
import io.aravind9643.punchnotch.util.duration
import io.aravind9643.punchnotch.util.shortDate
import io.aravind9643.punchnotch.util.timeLabel
import io.aravind9643.punchnotch.util.today
import java.time.LocalDate

@Composable
fun HistoryScreen(app: AppState, onMessage: (String) -> Unit) {
    var view by rememberSaveable { mutableStateOf("hours") }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Choice(listOf("hours" to "Hours", "activity" to "Activity"), view, { view = it })
        PageSwitch(view, { if (it == "hours") 0 else 1 }) { page ->
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (page == "hours") Hours(app) else Activity(app, onMessage)
            }
        }
    }
}

@Composable
private fun Hours(app: AppState) {
    var back by rememberSaveable { mutableIntStateOf(0) }
    val h24 = Local24Hour.current
    val week = remember(app.historyVersion, app.state, back) {
        WeekData.of(app, today().minusWeeks(back.toLong()))
    }
    val oldest = remember(app.historyVersion) { app.history.days().lastOrNull()?.date }
    val first = week.days.first().first
    val last = week.days.last().first

    Panel {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (back) { 0 -> "This week"; 1 -> "Last week"; else -> "$back weeks ago" },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                    Text(
                        "${shortDate(first)} to ${shortDate(last)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { back++ },
                    enabled = oldest != null && first.toString() > oldest,
                ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Earlier week") }
                IconButton(onClick = { back-- }, enabled = back > 0) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Later week")
                }
            }
            Row(Modifier.padding(top = 14.dp, bottom = 18.dp)) {
                Figure(duration(week.total), "worked", Modifier.weight(1f))
                Figure(week.average?.let(::duration) ?: "–", "average full day", Modifier.weight(1f))
            }
            WeekChart(week, height = 180.dp, axis = true)
        }
    }

    val rows = week.days.reversed().filter { it.second != null }
    if (rows.isEmpty()) {
        Text(
            if (oldest == null) "Your hours build up here each time PunchNotch reads your status."
            else "Nothing was recorded this week.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        rows.forEachIndexed { i, (date, row, _) -> Segment(i, rows.size) {
            val running = date == today() && app.state == "in"
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(dayLabel(date), style = MaterialTheme.typography.bodyLarge)
                    val from = row?.firstIn?.let { timeLabel(it, h24) }
                    val to = if (running) "now" else row?.lastOut?.let { timeLabel(it, h24) }
                    Text(
                        when {
                            from != null && to != null -> "$from to $to"
                            from != null -> "In at $from, check-out not seen"
                            to != null -> "Out at $to, check-in not seen"
                            else -> "Punch times not seen"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(row?.hours?.let(::duration) ?: "–", style = MaterialTheme.typography.titleMedium)
            }
        } }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Activity(app: AppState, onMessage: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var confirmClear by remember { mutableStateOf(false) }

    val all = remember(app.logVersion) { app.prefs.logLines().map(::parseEntry) }
    val shown = all.filter { e ->
        when (filter) {
            "punches" -> e.kind == Kind.PUNCH
            "problems" -> e.kind == Kind.FAILURE || e.kind == Kind.SKIPPED
            else -> true
        } && (query.isBlank() || query.lowercase() in "${headline(e)} ${e.message}".lowercase())
    }

    if (all.isEmpty()) {
        Text(
            "Punches, schedule changes and problems are listed here as they happen.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SearchBox(query, { query = it }, "Search activity")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in listOf("all" to "All", "punches" to "Punches", "problems" to "Problems")) {
                FilterChip(filter == value, { filter = value }, { Text(label) })
            }
        }
    }

    if (shown.isEmpty()) {
        Text(
            "Nothing matches.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
    }
    for ((date, entries) in shown.groupBy { it.date }) {
        Column {
            SectionLabel(logDay(date))
            Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                entries.forEachIndexed { i, e -> Segment(i, entries.size) { EntryRow(e) } }
            }
        }
    }
    if (all.size >= Prefs.LOG_LIMIT) {
        Text(
            "Only the latest ${Prefs.LOG_LIMIT} entries are kept.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalButton(
            onClick = { share(context, exportText(app, shown)) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text("Share record") }
        OutlinedButton(
            onClick = { confirmClear = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text("Clear activity") }
    }

    if (confirmClear) ConfirmDialog(
        "Clear activity?",
        "This removes all ${all.size} entries for good. Your hours are kept.",
        "Clear activity",
        onDismiss = { confirmClear = false },
    ) {
        app.clearLog()
        onMessage("Activity cleared")
    }
}

/** Log stamps carry no year, so take the most recent date that fits. */
private fun logDay(monthDay: String): String = runCatching {
    val now = today()
    val d = LocalDate.parse("${now.year}-$monthDay")
    dayLabel(if (d.isAfter(now)) d.minusYears(1) else d)
}.getOrDefault("Earlier")

private fun share(context: Context, body: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Attendance record")
        .putExtra(Intent.EXTRA_TEXT, body)
    context.startActivity(Intent.createChooser(send, "Share attendance record"))
}
