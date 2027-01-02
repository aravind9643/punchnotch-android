package io.aravind9643.punchnotch.feature.intro.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.punchnotch.ui.DayRail
import io.aravind9643.punchnotch.ui.NotchedShape
import io.aravind9643.punchnotch.ui.Span
import io.aravind9643.punchnotch.ui.extraColors

/**
 * A pretend Today card to try the punch button on, built from the real card's pieces. Nothing reaches Zoho:
 * a tap only moves a made-up day along, in at 9:30 and out at 6.
 */
@Composable
fun PunchDemo(modifier: Modifier = Modifier) {
    // 0: not yet in, 1: at work, 2: done for the day.
    var phase by rememberSaveable { mutableIntStateOf(0) }
    val extra = extraColors()
    val colors = MaterialTheme.colorScheme
    val running = phase == 1
    val span = when (phase) {
        1 -> Span(9 * 60 + 30, 13 * 60 + 30)
        2 -> Span(9 * 60 + 30, 18 * 60)
        else -> null
    }
    val paper by animateColorAsState(if (running) extra.hero else colors.surfaceContainerHigh, label = "paper")
    val ink = if (running) extra.onHero else colors.onSurface
    val muted = if (running) extra.onHeroMuted else colors.onSurfaceVariant

    Surface(
        shape = if (span != null) NotchedShape(24.dp, 14.dp, 38.dp) else MaterialTheme.shapes.extraLarge,
        color = paper,
        contentColor = ink,
        modifier = modifier.widthIn(max = 340.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                when (phase) { 1 -> "Checked in"; 2 -> "Checked out"; else -> "Good morning" },
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
            Text(
                when (phase) { 1 -> "Since 9:30 AM"; 2 -> "8 h 30 min worked"; else -> "Try the button" },
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
            Spacer(Modifier.height(16.dp))
            DayRail(span, running, ink = if (running) ink else colors.primary, paper = paper, muted = muted)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { phase = if (phase == 1) 2 else 1 },
                colors = if (running) ButtonDefaults.buttonColors(containerColor = extra.onHero, contentColor = extra.hero)
                else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(if (running) "Check out" else "Check in") }
        }
    }
}
