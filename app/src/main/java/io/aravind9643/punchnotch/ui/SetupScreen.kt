package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.SwitchRow
import io.aravind9643.punchnotch.R
import kotlinx.coroutines.CoroutineScope

/** First run: what this is, then the one thing it needs, a Zoho session. */
@Composable
fun SetupScreen(
    app: AppState,
    scope: CoroutineScope,
    onSignIn: () -> Unit,
    onNotify: () -> Unit,
    onDone: () -> Unit,
) {
    var triedSignIn by rememberSaveable { mutableStateOf(false) }
    val signedIn = app.state != "unknown"

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f).widthIn(max = MaxContentWidth).fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(16.dp))
                AppMark(72.dp)
                Spacer(Modifier.height(28.dp))
                if (signedIn) Ready(app, onNotify) else Welcome(app, triedSignIn)
            }
            Column(Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(top = 16.dp)) {
                if (app.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 14.dp))
                Button(
                    onClick = {
                        if (signedIn) {
                            app.prefs.setupDone = true
                            onDone()
                        } else {
                            triedSignIn = true
                            onSignIn()
                        }
                    },
                    enabled = !app.busy,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                ) {
                    Text(
                        when {
                            signedIn -> "Go to today"
                            app.busy -> "Checking with Zoho…"
                            else -> "Sign in to Zoho"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                if (!signedIn && triedSignIn && !app.busy) TextButton(
                    onClick = { app.refresh(scope) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) { Text("I've signed in, check again") }
            }
        }
    }
}

@Composable
fun AppMark(size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(MaterialTheme.shapes.large)
            .background(colorResource(R.color.ic_launcher_background)),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.4f))
    }
}

@Composable
private fun Welcome(app: AppState, triedSignIn: Boolean) {
    Text("Punch in without opening a browser", style = MaterialTheme.typography.headlineLargeEmphasized)
    Text(
        "PunchNotch checks you in and out of Zoho People, and keeps a record of your hours.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 26.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        Segment(0, 3) { Point("One button", "It always shows the punch you need next.") }
        Segment(1, 3) { Point("A schedule, if you want it", "For check-in, check-out or both, with days off.") }
        Segment(2, 3) { Point("Your password stays with Zoho", "You sign in on Zoho's own page. PunchNotch never sees it.") }
    }
    if (triedSignIn && !app.busy && app.error != null) Text(
        "Not connected yet. ${app.error}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun Point(title: String, detail: String) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Ready(app: AppState, onNotify: () -> Unit) {
    val first = app.employeeName.substringBefore(' ')
    Text(
        if (first.isBlank()) "You're connected" else "You're connected, $first",
        style = MaterialTheme.typography.headlineLargeEmphasized,
    )
    Text(
        "Zoho says you are checked ${app.state}. Two choices before you start:",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 26.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        SwitchRow(
            Icons.Rounded.TouchApp, "Ask before punching", app.confirmPunch, 0, 2,
            subtitle = "Avoids a stray tap being recorded",
        ) { app.changeConfirmPunch(it) }
        SwitchRow(
            Icons.Rounded.Notifications, "Notify me", app.notify, 1, 2,
            subtitle = "When a scheduled punch lands or fails",
        ) {
            app.changeNotify(it)
            if (it) onNotify()
        }
    }
}
