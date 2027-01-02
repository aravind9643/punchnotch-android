package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.aravind9643.punchnotch.data.local.History
import io.aravind9643.punchnotch.util.hourLabel
import io.aravind9643.punchnotch.util.minutesNow
import io.aravind9643.punchnotch.util.minutesOf

/** The stretch of a day spent at work, in minutes since midnight. */
data class Span(val from: Int, val to: Int)

/**
 * When [day] was worked. Falls back to check-in plus worked time if the
 * check-out was never seen, and null if not even the check-in was.
 */
fun spanOf(day: History.Day?, running: Boolean = false): Span? {
    val from = minutesOf(day?.firstIn) ?: return null
    val to = when {
        running -> minutesNow()
        else -> minutesOf(day?.lastOut) ?: (from + (day?.hours ?: 0) / 60)
    }
    return Span(from, to.coerceIn(from, 24 * 60))
}

/**
 * One day as a horizontal rail: hours along the edge, the worked stretch
 * filled in, and a hole punched at each end that has happened.
 */
@Composable
fun DayRail(
    span: Span?,
    running: Boolean,
    ink: Color,
    paper: Color,
    muted: Color,
    modifier: Modifier = Modifier,
) {
    val h24 = Local24Hour.current
    val first = minOf(6, (span?.from ?: 1440) / 60)
    val last = maxOf(22, ((span?.to ?: 0) + 59) / 60)

    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val radius = CornerRadius(size.height / 2)
            fun x(minute: Int) = size.height / 2 +
                (size.width - size.height) * (minute - first * 60) / ((last - first) * 60f)

            drawRoundRect(ink.copy(alpha = 0.16f), cornerRadius = radius)
            for (h in first + 1 until last) {
                drawCircle(ink.copy(alpha = 0.35f), 1.5.dp.toPx(), Offset(x(h * 60), center.y))
            }
            if (span != null) {
                val a = x(span.from) - size.height / 2
                val b = x(span.to) + size.height / 2
                drawRoundRect(ink, Offset(a, 0f), Size(b - a, size.height), radius)
                val hole = size.height * 0.26f
                drawCircle(paper, hole, Offset(x(span.from), center.y))
                // Still at work: the far end has not been punched yet.
                if (!running && span.to > span.from) drawCircle(paper, hole, Offset(x(span.to), center.y))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (h in listOf(first, (first + last) / 2, last)) {
                Text(hourLabel(h, h24), style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
    }
}
