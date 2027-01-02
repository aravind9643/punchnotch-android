package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.aravind9643.punchnotch.Clock
import io.aravind9643.punchnotch.History
import kotlinx.coroutines.delay

/** Whether the phone is set to 24-hour time. */
val Local24Hour = staticCompositionLocalOf { false }

/**
 * Colours Material has no role for, taken from the shared scheme so they
 * follow the accent and dark mode like everything else.
 */
@Immutable
data class Extra(
    val hero: Color,            // the Today card while checked in
    val onHero: Color,
    val onHeroMuted: Color,
    val chad: Color,            // the punched-out disc
    val notice: Color,          // needs attention, not broken
    val onNotice: Color,
)

@Composable
fun extraColors(): Extra = MaterialTheme.colorScheme.run {
    Extra(primary, onPrimary, onPrimary.copy(alpha = 0.78f), tertiary, tertiaryContainer, onTertiaryContainer)
}

/** Screens stop widening here, so tablets get margins, not stretched rows. */
val MaxContentWidth = 600.dp

/** A card with a half-circle punched out of its right edge, like the logo. */
class NotchedShape(private val corner: Dp, private val notch: Dp, private val centreY: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { notch.toPx() }
        val y = with(density) { centreY.toPx() }
        val x = if (layoutDirection == LayoutDirection.Ltr) size.width else 0f
        val card = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(with(density) { corner.toPx() })))
        }
        val bite = Path().apply { addOval(Rect(Offset(x, y), r)) }
        return Outline.Generic(Path.combine(PathOperation.Difference, card, bite))
    }
}

/** The current time, ticking every second while on screen. */
@Composable
fun rememberNow(): Long {
    val now by produceState(Clock.now()) {
        while (true) {
            delay(1000)
            value = Clock.now()
        }
    }
    return now
}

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

/** App-specific content on a card, coloured like the library's rows. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** A custom row in a segmented group; [index] and [count] round the group's ends, like ActionRow. */
@Composable
fun Segment(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val outer = 20.dp
    val inner = 4.dp
    Surface(
        shape = RoundedCornerShape(
            topStart = if (index == 0) outer else inner, topEnd = if (index == 0) outer else inner,
            bottomStart = if (index == count - 1) outer else inner, bottomEnd = if (index == count - 1) outer else inner,
        ),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** Rows of a segmented group sit this far apart. */
val SegmentGap = 2.dp
/** Something that needs the user, with at most one thing to do about it. */
@Composable
fun Notice(
    title: String,
    body: String,
    icon: ImageVector,
    error: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val extra = extraColors()
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else extra.onNotice
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (error) MaterialTheme.colorScheme.errorContainer else extra.notice,
        contentColor = content,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                if (action != null) {
                    TextButton(
                        onClick = onAction,
                        colors = ButtonDefaults.textButtonColors(contentColor = content),
                        contentPadding = PaddingValues(0.dp),
                    ) { Text(action) }
                }
            }
        }
    }
}

/** Pick one of a few, all visible. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    // Segments clip their labels at large text sizes; chips can wrap.
    if (LocalDensity.current.fontScale > 1.3f) {
        FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in options) {
                FilterChip(value == selected, { onSelect(value) }, { Text(label) })
            }
        }
        return
    }
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
        }
    }
}

fun Modifier.describedAs(text: String) = semantics(mergeDescendants = true) { contentDescription = text }
