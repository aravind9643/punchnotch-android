package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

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
