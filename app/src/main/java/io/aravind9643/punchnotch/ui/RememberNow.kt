package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import io.aravind9643.punchnotch.util.Clock
import kotlinx.coroutines.delay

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
