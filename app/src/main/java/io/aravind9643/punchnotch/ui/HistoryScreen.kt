package io.aravind9643.punchnotch.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.SearchBox
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.core.ui.motion.PageSwitch
import io.aravind9643.punchnotch.History
import io.aravind9643.punchnotch.Prefs
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** One week, ready to draw: each date with its record and worked stretch. */
class WeekData(
    val days: List<Triple<LocalDate, History.Day?, Span?>>,
    /** Still being worked, so it counts towards the total but not the average. */
    private val unfinished: LocalDate?,
) {
    private val worked = days.mapNotNull { it.second?.hours }
    val total = worked.sum()
    private val finished = days.filter { it.first != unfinished }.mapNotNull { it.second?.hours }
    val average = if (finished.isEmpty()) null else finished.sum() / finished.size

    companion object {
        fun of(app: AppState, day: LocalDate): WeekData {
            val byDate = app.history.days().associateBy { it.date }
            val running = today().takeIf { app.state == "in" }
            return WeekData(weekOf(day).map { d ->
                val row = byDate[d.toString()]
                Triple(d, row, spanOf(row, running = d == running))
            }, running)
        }
    }
}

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

// ---- hours ------------------------------------------------------------------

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

/**
 * Seven days side by side, each bar placed at the hours it was worked, so a
 * late start or a long evening shows as well as the total.
 */
@Composable
fun WeekChart(week: WeekData, height: Dp, axis: Boolean = false) {
    val h24 = Local24Hour.current
    val colors = MaterialTheme.colorScheme
    val spans = week.days.mapNotNull { it.third }
    val top = minOf(8, (spans.minOfOrNull { it.from } ?: 480) / 60)
    val bottom = maxOf(18, ((spans.maxOfOrNull { it.to } ?: 1080) + 59) / 60)

    Row {
        if (axis) {
            Column(Modifier.height(height).padding(end = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                for (h in listOf(top, (top + bottom) / 2, bottom)) {
                    Text(hourLabel(h, h24), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
        }
        for ((date, row, span) in week.days) {
            val isToday = date == today()
            val name = dayName(date.dayOfWeek.calendarDay(), TextStyle.FULL)
            Column(
                Modifier.weight(1f).describedAs("$name, ${row?.hours?.let(::duration) ?: "nothing recorded"}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.width(24.dp).height(height)) {
                    val radius = CornerRadius(size.width / 2)
                    drawRoundRect(colors.surfaceVariant.copy(alpha = 0.6f), cornerRadius = radius)
                    if (span != null) {
                        fun y(m: Int) = size.height * (m - top * 60) / ((bottom - top) * 60f)
                        val h = maxOf(y(span.to) - y(span.from), size.width)
                        val y0 = y(span.from).coerceAtMost(size.height - h)
                        drawRoundRect(colors.primary, Offset(0f, y0), Size(size.width, h), radius)
                        drawCircle(
                            colors.surfaceContainerLowest, size.width * 0.22f,
                            Offset(center.x, y0 + size.width / 2),
                        )
                    }
                }
                Text(
                    dayName(date.dayOfWeek.calendarDay(), TextStyle.NARROW),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isToday) colors.onPrimary else colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(CircleShape)
                        .background(if (isToday) colors.primary else Color.Transparent)
                        .widthIn(min = 24.dp)
                        .padding(vertical = 4.dp),
                )
            }
        }
    }
}

// ---- activity ---------------------------------------------------------------

/** What a log line amounts to, which matters more than its level. */
enum class Kind { PUNCH, SKIPPED, FAILURE, ROUTINE }

data class Entry(val date: String, val time: String, val kind: Kind, val message: String, val raw: String) {
    val isToday get() = date == today().format(DateTimeFormatter.ofPattern("MM-dd"))
}

private val LINE = Regex("""^\[(\d\d-\d\d) (\d\d:\d\d):\d\d]\s+(\w+)\s+([\s\S]*)$""")

fun parseEntry(line: String): Entry {
    val m = LINE.find(line)?.groupValues ?: return Entry("", "", Kind.ROUTINE, line, line)
    val message = m[4]
    val kind = when {
        m[3] == "ERROR" -> Kind.FAILURE
        message.startsWith("check-") && (" OK" in message || " seen —" in message) -> Kind.PUNCH
        message.startsWith("check-") && "skipped" in message -> Kind.SKIPPED
        else -> Kind.ROUTINE
    }
    return Entry(m[1], m[2], kind, message, line)
}

/** The log stores terse lines; this is how they read on screen. */
fun headline(e: Entry): Pair<String, String?> {
    val m = e.message
    val action = if (m.startsWith("check-in")) "in" else "out"
    return when {
        e.kind == Kind.PUNCH && " OK" in m -> "Checked $action" to "By PunchNotch"
        e.kind == Kind.PUNCH -> "Checked $action" to "Punched outside the app"
        e.kind == Kind.SKIPPED -> "Check-$action not needed" to "Zoho already had you checked $action"
        "never ran" in m -> "Check-$action didn't run" to "It ${m.substringAfter("— ")}"
        m.startsWith("check-") && " failed" in m ->
            "Check-$action failed" to m.substringAfter(": ").replaceFirstChar(Char::uppercase)
        m.startsWith("skipping ") -> "Day off added" to dayLabel(m.substringAfter("skipping "))
        m.startsWith("no longer skipping ") ->
            "Day off removed" to dayLabel(m.substringAfter("no longer skipping "))
        m.startsWith("check-") -> "Check-$action ${m.substringAfter(' ')}" to null
        else -> m.replaceFirstChar(Char::uppercase) to null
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

@Composable
private fun EntryRow(e: Entry) {
    val h24 = Local24Hour.current
    val colors = MaterialTheme.colorScheme
    val (title, detail) = headline(e)
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Box(
            Modifier.padding(top = 7.dp).size(10.dp).clip(CircleShape).background(
                when (e.kind) {
                    Kind.PUNCH -> colors.primary
                    Kind.FAILURE -> colors.error
                    Kind.SKIPPED -> extraColors().chad
                    Kind.ROUTINE -> colors.outlineVariant
                }
            )
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (e.kind == Kind.FAILURE) colors.error else colors.onSurfaceVariant,
            )
        }
        Text(
            timeLabel(e.time, h24),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp),
        )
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

/** Hours first, since that is what gets asked for; the log is the evidence. */
fun exportText(app: AppState, entries: List<Entry>): String = buildString {
    appendLine("Attendance record, ${today()}")
    if (app.employeeName.isNotBlank()) appendLine("${app.employeeName} (${app.employeeId})")
    val days = app.history.days().take(60)
    if (days.isNotEmpty()) {
        appendLine("\nHours")
        for (d in days) {
            val span = "${d.firstIn ?: "--:--"} to ${d.lastOut ?: "--:--"}"
            appendLine("${d.date}  $span  ${d.hours?.let(::duration) ?: "-"}")
        }
        val worked = days.mapNotNull { it.hours }
        appendLine("Total ${duration(worked.sum())} over ${worked.size} days")
    }
    appendLine("\nActivity")
    for (e in entries.reversed()) appendLine(e.raw)
}
