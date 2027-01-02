package io.aravind9643.punchnotch.feature.history.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.aravind9643.punchnotch.data.model.Entry
import io.aravind9643.punchnotch.data.model.Kind
import io.aravind9643.punchnotch.ui.Local24Hour
import io.aravind9643.punchnotch.ui.extraColors
import io.aravind9643.punchnotch.util.dayLabel
import io.aravind9643.punchnotch.util.timeLabel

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
fun EntryRow(e: Entry) {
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
