package io.aravind9643.punchnotch.feature.history.components

import io.aravind9643.punchnotch.util.calendarDay
import io.aravind9643.punchnotch.ui.describedAs
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import io.aravind9643.punchnotch.feature.history.WeekData
import io.aravind9643.punchnotch.ui.Local24Hour
import io.aravind9643.punchnotch.util.dayName
import io.aravind9643.punchnotch.util.duration
import io.aravind9643.punchnotch.util.hourLabel
import io.aravind9643.punchnotch.util.today
import java.time.format.TextStyle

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
