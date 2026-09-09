package dev.attendance.zoho.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.attendance.zoho.ZohoEngine
import kotlinx.coroutines.CoroutineScope

/**
 * First-run walkthrough.
 *
 * The app cannot do anything useful without a URL and a signed-in session, so
 * these are collected up front rather than leaving a first run that only shows
 * "not signed in" errors. Everything else has a working default and is
 * offered, not required.
 */
@Composable
fun SetupScreen(
    app: AppState,
    host: Activity,
    scope: CoroutineScope,
    onSignIn: () -> Unit,
    onDone: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var url by remember { mutableStateOf(app.prefs.zohoUrl) }

    val urlProblem = urlProblemOf(url)

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Spacer(Modifier.height(24.dp))

            StepDots(current = step, total = 4)

            Spacer(Modifier.height(28.dp))

            AnimatedContent(targetState = step, label = "step") { s ->
                when (s) {
                    0 -> Welcome()
                    1 -> UrlStep(url, urlProblem) { url = it }
                    2 -> SignInStep(app, scope, onSignIn)
                    else -> OptionsStep(app)
                }
            }

            Spacer(Modifier.height(32.dp))

            // Each step states its own gate, so the reason a step cannot be
            // passed is never a mystery.
            val blocked: String? = when (step) {
                1 -> urlProblem
                2 -> if (app.needsSignIn || app.state == "unknown")
                         "Sign in to continue." else null
                else -> null
            }

            Button(
                onClick = {
                    when (step) {
                        1 -> {
                            // Persisted here so the sign-in step loads the
                            // right page.
                            app.prefs.zohoUrl = url.trim()
                            step = 2
                            app.refresh(scope)
                        }
                        3 -> {
                            app.prefs.setupDone = true
                            onDone()
                        }
                        else -> step += 1
                    }
                },
                enabled = blocked == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when (step) {
                        0 -> "Get started"
                        3 -> "Finish"
                        else -> "Continue"
                    }
                )
            }

            if (blocked != null) {
                Text(
                    blocked,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusColors.warnColor(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                )
            }

            if (step > 0) {
                TextButton(
                    onClick = { step -= 1 },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp),
                ) { Text("Back") }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Blank or malformed URLs are rejected: nothing works without a real one. */
private fun urlProblemOf(url: String): String? {
    val u = url.trim()
    return when {
        u.isBlank() -> "The Zoho URL is required."
        !u.startsWith("https://") && !u.startsWith("http://") ->
            "Must start with https://"
        // A bare host would load, but not the page the selectors need.
        !u.contains("/") || u.length < 12 -> "That does not look like a full URL."
        else -> null
    }
}

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (i in 0 until total) {
            val active = i <= current
            val width by animateFloatAsState(
                if (i == current) 28f else 8f, label = "dot"
            )
            Box(
                Modifier
                    .height(8.dp)
                    .width(width.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
            )
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, body: String) {
    Column {
        Box(
            Modifier
                .size(52.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Welcome() {
    Column {
        StepHeader(
            Icons.Default.Schedule,
            "Zoho Attendance",
            "Check in and out from here, or let a schedule do it for you.",
        )
        Spacer(Modifier.height(24.dp))
        for ((title, detail) in listOf(
            "Punches the real page" to
                "It drives your Zoho page in the background — no private API, " +
                    "and nothing is sent anywhere else.",
            "Schedule either punch" to
                "Check in, check out, or both. Schedule only the one you tend " +
                    "to miss.",
            "Everything is logged" to
                "Every punch is recorded so you can confirm it landed.",
        )) {
            Row(Modifier.padding(bottom = 16.dp)) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = StatusColors.inColor(),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun UrlStep(url: String, problem: String?, onChange: (String) -> Unit) {
    Column {
        StepHeader(
            Icons.Default.Link,
            "Your Zoho address",
            "The attendance page the app reads and punches from.",
        )
        Spacer(Modifier.height(20.dp))

        OutlinedTextField(
            value = url,
            onValueChange = onChange,
            label = { Text("Zoho ESS URL") },
            placeholder = {
                Text(
                    ZohoEngine.URL_EXAMPLE,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            isError = problem != null && url.isNotBlank(),
            supportingText = {
                Text(
                    when {
                        url.isBlank() -> "Required."
                        problem != null -> problem
                        else -> "Looks right."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        url.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant
                        problem != null -> MaterialTheme.colorScheme.error
                        else -> StatusColors.inColor()
                    },
                )
            },
            minLines = 2,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "Sign in to Zoho People in a browser, open your attendance " +
                "overview, and copy the whole address.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SignInStep(app: AppState, scope: CoroutineScope, onSignIn: () -> Unit) {
    val signedIn = !app.needsSignIn && app.state != "unknown"

    Column {
        StepHeader(
            Icons.Default.Lock,
            "Sign in to Zoho",
            "Sign in once on Zoho's own page. The app reuses that session and " +
                "never sees your password.",
        )
        Spacer(Modifier.height(20.dp))

        if (signedIn) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(StatusColors.inColor().copy(alpha = 0.12f))
                    .padding(16.dp),
            ) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = StatusColors.inColor(),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Signed in",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    if (app.employeeName.isNotBlank()) {
                        Text(
                            "${app.employeeName} (${app.employeeId})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            Button(
                onClick = onSignIn,
                enabled = !app.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Open Zoho sign-in") }

            if (app.busy) {
                LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                )
                Text(
                    "Checking the session…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                OutlinedButton(
                    onClick = { app.refresh(scope) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) { Text("I have signed in — check again") }

                app.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusColors.warnColor(),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionsStep(app: AppState) {
    val prefs = app.prefs
    var confirm by remember { mutableStateOf(prefs.confirmBeforePunch) }
    var notify by remember { mutableStateOf(prefs.notify) }

    Column {
        StepHeader(
            Icons.Default.CheckCircle,
            "A couple of choices",
            "Both can be changed later in Settings.",
        )
        Spacer(Modifier.height(12.dp))

        SetupToggle(
            "Confirm before punching",
            "Ask first, so a stray tap cannot record attendance.",
            confirm,
        ) { confirm = it; prefs.confirmBeforePunch = it }

        SetupToggle(
            "Notify me about scheduled punches",
            "Tells you whether a scheduled punch landed.",
            notify,
        ) { notify = it; prefs.notify = it }

        Spacer(Modifier.height(16.dp))
        Text(
            "Scheduled punches are off until you set them up on the Schedule " +
                "tab.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SetupToggle(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
