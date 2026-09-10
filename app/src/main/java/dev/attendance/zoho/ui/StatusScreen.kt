package dev.attendance.zoho.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.attendance.zoho.PunchScheduler
import kotlinx.coroutines.CoroutineScope
import java.util.Calendar

@Composable
fun StatusScreen(
    app: AppState,
    scope: CoroutineScope,
    onPunch: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {

        // ---- hero
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    if (app.employeeName.isNotBlank())
                        "${app.employeeName}  (${app.employeeId})"
                    else "Zoho Attendance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (app.role.isNotBlank()) {
                    Text(
                        app.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(14.dp))
                StatusChip(app.state)

                Spacer(Modifier.height(14.dp))
                Text(
                    "WORKED TODAY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                WorkedTime(app)

                Spacer(Modifier.height(2.dp))
                // Keeps showing the last known status while refreshing: the
                // progress bar already says it is busy, and replacing this
                // line made the reading vanish on every poll.
                Text(
                    when {
                        app.error != null && !app.busy -> app.error!!
                        else -> buildString {
                            append(app.statusText.ifBlank { "—" })
                            app.lastRead?.let { append(" · read $it") }
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (app.error != null) StatusColors.warnColor()
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(18.dp))

                // On a first install there is no session, so signing in is the
                // only useful action; punch buttons would just be disabled.
                if (app.needsSignIn) {
                    Button(
                        onClick = {
                            context.startActivity(
                                android.content.Intent(
                                    context,
                                    dev.attendance.zoho.LoginActivity::class.java,
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sign in to Zoho") }
                    Text(
                        "Sign in once and the app reuses that session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = { onPunch("in") },
                        enabled = app.canCheckIn,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Login, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check in")
                    }
                    Button(
                        onClick = { onPunch("out") },
                        enabled = app.canCheckOut,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check out")
                    }
                }

                // A disabled button with no explanation reads as broken.
                val blocked = if (!app.canCheckIn) app.punchBlockedReason("in")
                              else app.punchBlockedReason("out")
                AnimatedVisibility(blocked != null && !app.busy) {
                    Text(
                        blocked ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { app.refresh(scope) },
                    enabled = !app.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Refresh")
                }

                // The single busy indicator for the whole app: a thin line,
                // less intrusive than a spinner replacing the content, and it
                // covers pulls, polls and punches alike.
                AnimatedVisibility(app.busy) {
                    LinearProgressIndicator(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                    )
                }
            }
        }

        MissedPunchCard(app)
        NextScheduledCard(app)
        RecentCard(app)
    }
}

@Composable
private fun StatusChip(state: String) {
    val label = when (state) {
        "in" -> "Checked in"
        "out" -> "Checked out"
        else -> "Unknown"
    }
    val colour = when (state) {
        "in" -> StatusColors.inColor()
        "out" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> StatusColors.warnColor()
    }
    val animated by animateColorAsState(colour, label = "chip")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(animated.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        // Pulse only while checked in: a moving dot on a static state is
        // noise rather than information.
        val pulse = if (state == "in") {
            val t = rememberInfiniteTransition(label = "pulse")
            t.animateFloat(
                initialValue = 1f, targetValue = 0.35f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "alpha",
            ).value
        } else 1f

        Box(
            Modifier
                .size(9.dp)
                .alpha(pulse)
                .clip(CircleShape)
                .background(animated)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = animated,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Worked time, counting locally between reads while checked in. */
@Composable
private fun WorkedTime(app: AppState) {
    var display by remember { mutableStateOf("--:--:--") }

    LaunchedEffect(app.worked, app.state, app.stale, app.prefs.showSeconds) {
        val parts = app.worked.split(":").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) {
            display = "--:--:--"
            return@LaunchedEffect
        }

        var total = parts[0] * 3600L + parts[1] * 60L + parts[2]
        fun render(t: Long) =
            if (app.prefs.showSeconds)
                "%02d:%02d:%02d".format(t / 3600, (t % 3600) / 60, t % 60)
            else "%02d:%02d".format(t / 3600, (t % 3600) / 60)

        display = render(total)

        // Zoho's timer only advances while checked in, and a stale reading
        // must not keep incrementing.
        if (app.state != "in" || app.stale) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1000)
            total++
            display = render(total)
        }
    }

    // Counting on from a failed read would show a confidently wrong number,
    // so the display dims and says so instead.
    Text(
        display,
        style = MaterialTheme.typography.displayMedium,
        fontWeight = FontWeight.Light,
        color = if (app.stale) MaterialTheme.colorScheme.outline
                else MaterialTheme.colorScheme.onSurface,
    )
    if (app.stale && app.lastRead != null) {
        Text(
            "Not updating — last read at ${app.lastRead}",
            style = MaterialTheme.typography.bodySmall,
            color = StatusColors.warnColor(),
        )
    }
}

@Composable
private fun NextScheduledCard(app: AppState) {
    val s = app.schedule

    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            SectionLabel("Next scheduled")

            if (!s.enabled) {
                Text(
                    "Scheduled punches are off.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Turn them on from the Schedule tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                return@Column
            }

            val days = PunchScheduler.daysForMode(s.mode, s.days)
            val skip = app.skipDates.toSet()
            var any = false

            for ((label, enabled, time) in listOf(
                Triple("Check in", s.punchIn, s.inTime),
                Triple("Check out", s.punchOut, s.outTime),
            )) {
                // Skipped dates are honoured, so this matches what fires.
                val at = if (enabled) PunchScheduler.nextUnskipped(
                    time, days, s.mode, s.onceDate, skip
                ) else null
                if (enabled) any = true

                // Three distinct cases, and only one of them is a problem:
                // left manual on purpose, armed and due, or armed with no
                // remaining occurrence.
                val (value, tint) = when {
                    !enabled -> "Manual" to MaterialTheme.colorScheme.onSurfaceVariant
                    at == null -> "won't fire" to StatusColors.warnColor()
                    else -> friendly(at) to MaterialTheme.colorScheme.onSurface
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (enabled) FontWeight.SemiBold
                                     else FontWeight.Normal,
                        color = tint,
                    )
                }
            }

            if (!any) {
                Text(
                    "No punches selected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusColors.warnColor(),
                )
            }
        }
    }
}

/**
 * Warns about today's missed scheduled punches.
 *
 * A missed punch buried among log entries is barely better than silence:
 * the whole point is that you need to act on it, so it belongs where the
 * punch buttons are.
 */
@Composable
private fun MissedPunchCard(app: AppState) {
    @Suppress("UNUSED_EXPRESSION") app.logVersion

    val missed = remember(app.logVersion) {
        app.prefs.logLines()
            .filter { it.contains("never ran") }
            .filter { it.contains("] ") && it.substringAfter('[').startsWith(todayPrefix()) }
    }
    if (missed.isEmpty()) return

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                if (missed.size == 1) "A scheduled punch did not run"
                else "${missed.size} scheduled punches did not run",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                "The alarm never fired — Android may have stopped the app. " +
                    "Punch manually if the record matters, and check battery " +
                    "optimisation in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Today in the log's "MM-dd" stamp form. */
private fun todayPrefix(): String =
    java.text.SimpleDateFormat("MM-dd", java.util.Locale.US)
        .format(java.util.Date())

@Composable
private fun RecentCard(app: AppState) {
    @Suppress("UNUSED_EXPRESSION") app.logVersion

    // Punches and failures first: a card three rows tall should not be
    // filled with bookkeeping while the punches sit just out of view.
    val lines = remember(app.logVersion) {
        val all = app.prefs.logLines()
        val interesting = all.filter {
            it.contains(" OK") || it.contains(" seen —") ||
                it.contains("ERROR") || it.contains("skipped")
        }
        (if (interesting.size >= 3) interesting else interesting + all).distinct().take(3)
    }

    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            SectionLabel("Recent")

            if (lines.isEmpty()) {
                Text(
                    "No activity yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Punches appear here once they happen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                return@Column
            }

            val re = Regex("""^\[(\S+)\s(\S+)]\s+(\w+)\s+([\s\S]*)$""")
            for (line in lines) {
                val m = re.find(line)
                val time = m?.groupValues?.get(2)?.substringBeforeLast(':') ?: ""
                val level = m?.groupValues?.get(3) ?: "INFO"
                val message = m?.groupValues?.get(4) ?: line

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(30.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(
                                if (level == "ERROR") MaterialTheme.colorScheme.error
                                else StatusColors.inColor()
                            )
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        time,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.width(44.dp),
                    )
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(bottom = 10.dp),
    )
}

/** "Today 9:58 AM" / "Tomorrow 8:21 PM" / "Wed 10 Sep, 9:58 AM". */
fun friendly(at: Calendar): String {
    val now = Calendar.getInstance()
    val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
        .format(at.time)
    val delta = at.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR)
    return when (delta) {
        0 -> "Today $time"
        1 -> "Tomorrow $time"
        else -> java.text.SimpleDateFormat(
            "EEE d MMM, h:mm a", java.util.Locale.getDefault()
        ).format(at.time)
    }
}
