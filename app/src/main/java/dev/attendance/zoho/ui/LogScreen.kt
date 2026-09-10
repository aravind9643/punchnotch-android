package dev.attendance.zoho.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.attendance.zoho.History
import dev.attendance.zoho.Prefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** One parsed log row. [repeats] counts a run of identical messages. */
private data class Entry(
    val stamp: String,      // "MM-dd HH:mm:ss"
    val level: String,      // INFO | ERROR | WARN
    val message: String,
    val raw: String,
    val repeats: Int = 1,
) {
    val date get() = stamp.substringBefore(' ')
    val time get() = stamp.substringAfter(' ', "")
}

private val LINE = Regex("""^\[(\d\d-\d\d \d\d:\d\d:\d\d)]\s+(\w+)\s+([\s\S]*)$""")

private fun parse(line: String): Entry {
    val m = LINE.find(line)
        ?: return Entry("", "INFO", line, line)
    return Entry(m.groupValues[1], m.groupValues[2].uppercase(), m.groupValues[3], line)
}

/**
 * Collapses consecutive identical messages on the same day into one row.
 *
 * Repeated re-arms would otherwise push real punches off the screen.
 */
private fun collapse(entries: List<Entry>): List<Entry> {
    val out = mutableListOf<Entry>()
    for (e in entries) {
        val last = out.lastOrNull()
        if (last != null && last.message == e.message && last.date == e.date) {
            // Keeps the newest timestamp, since the list is newest-first.
            out[out.size - 1] = last.copy(repeats = last.repeats + 1)
        } else {
            out.add(e)
        }
    }
    return out
}

/**
 * What an entry represents, for filtering and counting.
 *
 * The log is a stream of events, but the question worth asking is "did my
 * punches land", so punches are classified apart from bookkeeping.
 */
private enum class Kind { PUNCH_OK, PUNCH_SKIPPED, FAILURE, TEST, ROUTINE }

private fun kindOf(e: Entry): Kind = when {
    e.level == "ERROR" -> Kind.FAILURE
    e.message.startsWith("test run") -> Kind.TEST
    // "check-in OK (...)" — the app made the punch itself.
    e.message.contains(" OK") -> Kind.PUNCH_OK
    // "check-in seen — punched elsewhere": made on Zoho's site, but just as
    // real a punch, so it counts towards the day.
    e.message.contains(" seen —") -> Kind.PUNCH_OK
    // Logged as INFO, but a schedule that did nothing is worth surfacing.
    e.message.contains("skipped") -> Kind.PUNCH_SKIPPED
    else -> Kind.ROUTINE
}

/** Colour by the kind of event, so the list is scannable at a glance. */
@Composable
private fun kindColour(e: Entry): Color = when (kindOf(e)) {
    Kind.FAILURE -> MaterialTheme.colorScheme.error
    Kind.PUNCH_SKIPPED -> StatusColors.warnColor()
    // A punch is the event that actually matters.
    Kind.PUNCH_OK -> StatusColors.inColor()
    Kind.TEST -> MaterialTheme.colorScheme.primary
    // Routine bookkeeping: present, but visually quiet.
    Kind.ROUTINE -> MaterialTheme.colorScheme.outline
}

/**
 * Today's punches, drawn from the log.
 *
 * Reconstructed from log messages rather than stored separately: the log is
 * already the record of what happened, and a second source could disagree
 * with it.
 */
@Composable
private fun TodayCard(app: AppState, all: List<Entry>) {
    val today = all.filter { it.date == todayStamp() }
    // Oldest first, so the day reads in order.
    val punches = today.reversed().filter {
        kindOf(it) == Kind.PUNCH_OK
    }
    val failures = today.count { kindOf(it) == Kind.FAILURE }

    // Matches both wordings: "check-in OK (…)" from the app's own punch, and
    // "check-in seen — punched elsewhere" from one made on Zoho's site.
    val inAt = punches.firstOrNull { it.message.startsWith("check-in") }?.time
    val outAt = punches.lastOrNull { it.message.startsWith("check-out") }?.time

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Today")
                Spacer(Modifier.weight(1f))
                // Zoho's own figure, which is authoritative and available
                // even when the app recorded none of today's punches.
                if (app.worked.isNotBlank()) {
                    Text(
                        app.worked,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (app.state == "in") StatusColors.inColor()
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }

            if (inAt == null && outAt == null && failures == 0) {
                // Being checked in with nothing logged is normal, not a
                // gap: it means the punch was made on Zoho's site before
                // the app was watching.
                Text(
                    if (app.state == "in") "Checked in — punched outside the app."
                    else "No punches recorded today.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (app.state == "in")
                        "Zoho reports ${app.worked.ifBlank { "no time yet" }} worked. " +
                            "Punches from here on are recorded."
                    else "Punches made here or on Zoho's site both appear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                return@Column
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                PunchStamp("Checked in", inAt, Modifier.weight(1f))
                PunchStamp("Checked out", outAt, Modifier.weight(1f))
            }

            // Only meaningful once both ends of the day are known.
            val span = elapsedBetween(inAt, outAt)
            if (span != null) {
                Text(
                    "$span between punches",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            if (failures > 0) {
                Text(
                    "$failures failure${if (failures > 1) "s" else ""} today — " +
                        "check the entries below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/**
 * Recent days, from the durable history rather than the rolling log.
 *
 * The log drops its oldest entries, so it cannot answer "how many hours last
 * week". This reads the day store, which keeps roughly a year.
 */
@Composable
private fun HistoryCard(app: AppState) {
    @Suppress("UNUSED_EXPRESSION") app.historyVersion

    var showAll by rememberSaveable { mutableStateOf(false) }
    val window = if (showAll) 30 else 7
    val days = remember(app.historyVersion, showAll) { app.history.since(window) }

    // Today is already covered by the card above, and is still in progress.
    val past = days.filter { it.date != History.today() }
    if (past.isEmpty()) return

    val known = past.filter { it.workedSeconds >= 0 }
    val totalSeconds = known.sumOf { it.workedSeconds }

    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(if (showAll) "Last 30 days" else "Last 7 days")
                Spacer(Modifier.weight(1f))
                if (known.isNotEmpty()) {
                    Text(
                        "%dh %02dm total".format(
                            totalSeconds / 3600, (totalSeconds % 3600) / 60
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }

            for (d in past) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        dayName(d.date),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.width(96.dp),
                    )
                    Text(
                        listOfNotNull(d.firstIn, d.lastOut).joinToString(" – ")
                            .ifBlank { "—" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        d.worked ?: "—",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (d.worked == null)
                            MaterialTheme.colorScheme.outline
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (known.size > 1) {
                Text(
                    "Average %dh %02dm over %d day%s".format(
                        (totalSeconds / known.size) / 3600,
                        ((totalSeconds / known.size) % 3600) / 60,
                        known.size,
                        if (known.size > 1) "s" else "",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            TextButton(
                onClick = { showAll = !showAll },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text(if (showAll) "Show last 7 days" else "Show last 30 days") }
        }
    }
}

/** "Today" / "Yesterday" / "Wed 10 Sep" from a yyyy-MM-dd key. */
private fun dayName(iso: String): String {
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)
    }.getOrNull() ?: return iso

    val c = Calendar.getInstance()
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
    c.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)

    return when (iso) {
        todayKey -> "Today"
        yesterdayKey -> "Yesterday"
        else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(parsed)
    }
}

@Composable
private fun PunchStamp(label: String, time: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Text(
            time?.let { to12h(it.substringBeforeLast(':')) } ?: "—",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (time == null) MaterialTheme.colorScheme.outline
                    else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** "10h 23m" between two "HH:mm:ss" stamps, or null if either is missing. */
private fun elapsedBetween(from: String?, to: String?): String? {
    if (from == null || to == null) return null
    fun secs(s: String): Int? {
        val p = s.split(":").mapNotNull { it.toIntOrNull() }
        return if (p.size < 2) null else p[0] * 3600 + p[1] * 60 + (p.getOrNull(2) ?: 0)
    }
    val a = secs(from) ?: return null
    val b = secs(to) ?: return null
    if (b <= a) return null
    val d = b - a
    return "${d / 3600}h ${(d % 3600) / 60}m"
}

@Composable
fun LogScreen(app: AppState, onMessage: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var level by rememberSaveable { mutableStateOf("all") }
    var showClear by remember { mutableStateOf(false) }
    // Distinguishes "you just cleared this" from "nothing has happened yet".
    // Session-scoped on purpose: it describes something the user did here, and
    // must not still claim "just cleared" on a later visit.
    var clearedHere by remember { mutableStateOf(false) }

    // logVersion in the key so the list rebuilds after a punch or a clear.
    val all = remember(app.logVersion) { app.prefs.logLines().map(::parse) }

    val shown = collapse(
        all.filter { e ->
            val k = kindOf(e)
            val matchesFilter = when (level) {
                "punches" -> k == Kind.PUNCH_OK || k == Kind.PUNCH_SKIPPED
                "problems" -> k == Kind.FAILURE || k == Kind.PUNCH_SKIPPED
                else -> true
            }
            matchesFilter &&
                (query.isBlank() || e.raw.contains(query, ignoreCase = true))
        }
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {

        // ---- counts
        // Outcomes, not line counts: "11 entries" went up when the app
        // re-armed an alarm, which answered nothing worth asking.
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Scoped to the last seven days: a lifetime total says little,
            // and "0 skipped" forever is a tile earning no space.
            val recent = all.filter { it.date in lastSevenDays() }
            val punches = recent.count { kindOf(it) == Kind.PUNCH_OK }
            val failures = recent.count { kindOf(it) == Kind.FAILURE }
            val daysWorked = recent
                .filter { kindOf(it) == Kind.PUNCH_OK }
                .map { it.date }
                .distinct()
                .size

            Tile(
                "Punches",
                punches.toString(),
                Modifier.weight(1f),
                caption = "last 7 days",
                tint = if (punches > 0) StatusColors.inColor() else null,
            )
            Tile(
                "Days",
                daysWorked.toString(),
                Modifier.weight(1f),
                caption = "with activity",
            )
            Tile(
                "Failed",
                failures.toString(),
                Modifier.weight(1f),
                caption = if (failures > 0) "needs a look" else "all clear",
                tint = if (failures > 0) MaterialTheme.colorScheme.error else null,
            )
        }

        // ---- today
        // The log answers "what happened"; this answers the question actually
        // worth asking: did today's punches land?
        TodayCard(app, all)

        // ---- history
        HistoryCard(app)

        // ---- filters
        // No card: a search field and chips are controls, and wrapping them in
        // a surface made them compete with the entry list for attention.
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search the log") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                AnimatedVisibility(query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Clear, "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )

        // Filter by what happened, not by log level: a punch that was skipped
        // is logged as INFO, so an "Errors" filter hid a schedule that
        // silently did nothing.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in listOf(
                "all" to "All",
                "punches" to "Punches",
                "problems" to "Problems",
            )) {
                FilterChip(
                    selected = level == value,
                    onClick = { level = value },
                    label = { Text(label) },
                )
            }
        }

        // ---- actions
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(
                onClick = {
                    if (shown.isEmpty()) {
                        onMessage("Nothing to share.")
                    } else {
                        // Share rather than copy: a month of entries is
                        // unwieldy on the clipboard, and the share sheet
                        // still offers copying as one of its options.
                        // Exports what is on screen, so filtering to Punches
                        // first yields a clean record instead of every
                        // re-arm.
                        shareText(
                            context,
                            subject = "Zoho attendance log",
                            body = buildExport(app, shown),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share")
            }
            OutlinedButton(
                onClick = {
                    if (all.isEmpty()) onMessage("The log is already empty.")
                    else showClear = true
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Clear, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clear")
            }
        }

        // ---- entries
        Card(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                if (shown.isEmpty()) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            when {
                                all.isNotEmpty() -> "Nothing matches the current filter."
                                clearedHere -> "Log cleared."
                                else -> "No activity yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            when {
                                all.isNotEmpty() -> "Try a different search or level."
                                clearedHere ->
                                    "New punches and schedule changes will appear here."
                                else -> "Punches, schedule changes and errors are " +
                                    "recorded here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                } else {
                    // Group headers make a long log scannable by day.
                    var lastDate: String? = null
                    for (e in shown) {
                        if (e.date != lastDate) {
                            lastDate = e.date
                            Text(
                                dayLabel(e.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(
                                    start = 18.dp, end = 18.dp,
                                    top = 14.dp, bottom = 6.dp,
                                ),
                            )
                            HorizontalDivider(
                                Modifier.padding(horizontal = 18.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 7.dp),
                        ) {
                            // Colour by what happened, not just severity: a
                            // punch matters more than a re-arm, and an all-green
                            // list carries no information.
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(kindColour(e))
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                e.time.substringBeforeLast(':'),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.outline,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                e.message,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            // Runs of the same message are collapsed to keep
                            // repeated noise from burying real events.
                            if (e.repeats > 1) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "×${e.repeats}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                    // The log is capped, so say when the oldest entries have
                    // been dropped rather than implying this is all of it.
                    if (all.size >= Prefs.LOG_LIMIT) {
                        Text(
                            "Showing the most recent ${Prefs.LOG_LIMIT} entries. " +
                                "Older ones are discarded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(
                                start = 18.dp, end = 18.dp, top = 12.dp,
                            ),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("Clear the log?") },
            text = { Text("All ${all.size} entries will be removed. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showClear = false
                    app.prefs.clearLog()
                    app.noteLogChanged()
                    clearedHere = true
                    onMessage("Log cleared.")
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun Tile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    tint: Color? = null,
) {
    Card(shape = MaterialTheme.shapes.large, modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint ?: MaterialTheme.colorScheme.onSurface,
            )
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
            )
            // Says what the number is scoped to, so a bare count is never
            // ambiguous about the period it covers.
            if (caption != null) {
                Text(
                    caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The last seven date stamps in the log's "MM-dd" form. */
private fun lastSevenDays(): Set<String> {
    val fmt = SimpleDateFormat("MM-dd", Locale.US)
    val c = Calendar.getInstance()
    return (0 until 7).map {
        val s = fmt.format(c.time)
        c.add(Calendar.DAY_OF_YEAR, -1)
        s
    }.toSet()
}

@Composable
private fun levelColour(level: String): Color = when (level) {
    "ERROR" -> MaterialTheme.colorScheme.error
    "WARN" -> StatusColors.warnColor()
    else -> StatusColors.inColor()
}

private fun todayStamp(): String =
    SimpleDateFormat("MM-dd", Locale.US).format(java.util.Date())

private fun yesterdayStamp(): String {
    val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return SimpleDateFormat("MM-dd", Locale.US).format(c.time)
}

/** "TODAY" / "YESTERDAY" / "09 SEP". */
private fun dayLabel(date: String): String = when {
    date.isBlank() -> "EARLIER"
    date == todayStamp() -> "TODAY"
    date == yesterdayStamp() -> "YESTERDAY"
    else -> runCatching {
        val d = SimpleDateFormat("MM-dd", Locale.US).parse(date)!!
        SimpleDateFormat("d MMM", Locale.getDefault()).format(d).uppercase()
    }.getOrDefault(date)
}

private fun shareText(context: Context, subject: String, body: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(send, subject))
}

/**
 * A readable export: the day history first, then the log entries.
 *
 * The history is what someone querying your hours actually wants; the log
 * is the evidence behind it. Oldest last in the log, matching the on-screen
 * order, so the file reads the same way the screen does.
 */
private fun buildExport(app: AppState, shown: List<Entry>): String = buildString {
    appendLine("Zoho attendance export")
    appendLine(
        SimpleDateFormat("EEE d MMM yyyy, HH:mm", Locale.getDefault())
            .format(java.util.Date())
    )
    if (app.employeeName.isNotBlank()) {
        appendLine("${app.employeeName} (${app.employeeId})")
    }
    appendLine()

    val days = app.history.days()
    if (days.isNotEmpty()) {
        appendLine("Days")
        appendLine("----")
        for (d in days.take(60)) {
            val span = listOfNotNull(d.firstIn, d.lastOut).joinToString(" - ")
                .ifBlank { "-" }
            appendLine("${d.date}  ${span.padEnd(15)}  ${d.worked ?: "-"}")
        }
        val known = days.filter { it.workedSeconds >= 0 }
        if (known.isNotEmpty()) {
            val total = known.sumOf { it.workedSeconds }
            appendLine()
            appendLine(
                "Total %dh %02dm over %d days".format(
                    total / 3600, (total % 3600) / 60, known.size
                )
            )
        }
        appendLine()
    }

    appendLine("Log")
    appendLine("---")
    for (e in shown.reversed()) {
        appendLine(if (e.repeats > 1) "${e.raw}  (x${e.repeats})" else e.raw)
    }
}
