package io.aravind9643.punchnotch.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.aravind9643.core.lock.LockRow
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.AppearanceSection
import io.aravind9643.core.ui.components.ChoiceDialog
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.SettingsGroup
import io.aravind9643.core.ui.components.SwitchRow
import io.aravind9643.core.ui.intro.TutorialRow
import io.aravind9643.core.ui.notify.canPostNotifications
import io.aravind9643.core.update.UpdateRow
import androidx.compose.ui.res.stringResource
import io.aravind9643.punchnotch.BuildConfig
import io.aravind9643.punchnotch.R
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.ui.Panel
import io.aravind9643.punchnotch.util.batteryLimited
import io.aravind9643.punchnotch.util.openBatterySettings

@Composable
fun SettingsScreen(app: AppState, onSignIn: () -> Unit, onNotify: () -> Unit, onTour: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val look by app.themeStore.settings.collectAsState()
    var confirmSignOut by remember { mutableStateOf(false) }
    var editLocation by remember { mutableStateOf(false) }
    var editInterval by remember { mutableStateOf(false) }

    Column {
        SettingsGroup("Zoho account") {
            Panel {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        app.employeeName.ifBlank { if (app.needsSignIn) "Signed out" else "Name not read yet" },
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    val detail = listOf(app.role, app.employeeId).filter { it.isNotBlank() }.joinToString(", ")
                    if (detail.isNotEmpty()) Muted(detail)
                    if (app.prefs.zohoUrl.isNotBlank()) {
                        Muted(app.prefs.zohoUrl.substringAfter("://").substringBefore("#").trimEnd('/'))
                    }
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = onSignIn, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(if (app.needsSignIn) "Sign in" else "Sign in again")
                        }
                        if (!app.needsSignIn) OutlinedButton(
                            onClick = { confirmSignOut = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Sign out") }
                    }
                }
            }
        }

        SettingsGroup("Punching") {
            SwitchRow(
                Icons.Rounded.TouchApp, "Ask before punching", app.confirmPunch, 0, 3,
                subtitle = "Avoids a stray tap being recorded",
            ) { app.changeConfirmPunch(it) }
            SwitchRow(
                Icons.Rounded.Notifications, "Notify me", app.notify, 1, 3,
                subtitle = if (app.notify && !canPostNotifications(context)) "On here, but Android is blocking them"
                else "When a scheduled punch lands or fails",
            ) {
                app.changeNotify(it)
                if (it) onNotify()
            }
            ActionRow(
                Icons.Rounded.Place, "Location sent to Zoho", 2, 3,
                subtitle = app.location.ifBlank { "None. Zoho is told location was declined." },
            ) { editLocation = true }
        }

        AppearanceSection(look, onChange = { new -> app.themeStore.update { new } })

        SettingsGroup("Display") {
            SwitchRow(Icons.Rounded.Timer, "Show seconds", app.showSeconds, 0, 2, subtitle = "In today's worked time") {
                app.changeShowSeconds(it)
            }
            ActionRow(
                Icons.Rounded.Schedule, "Read status every", 1, 2,
                subtitle = minutes(app.pollMinutes) + ", while the app is open",
            ) { editInterval = true }
        }

        // The lock and the updater only exist in the real app, not in tests.
        val lock = app.lock
        if (lock != null) SettingsGroup("Privacy") {
            LockRow(lock, 0, 1)
        }

        val updater = app.updater
        val count = if (updater != null) 3 else 2
        SettingsGroup("Help") {
            ActionRow(
                Icons.Rounded.BatterySaver, "Battery saving", 0, count,
                subtitle = if (batteryLimited(context)) "On. Scheduled punches may be late or missed."
                else "Off for PunchNotch, so alarms run more reliably",
            ) { openBatterySettings(context) }
            if (updater != null) {
                val state by updater.state.collectAsState()
                UpdateRow(updater, state, BuildConfig.VERSION_NAME, 1, count)
            }
            TutorialRow(count - 1, count, onTour)
        }

        Column(Modifier.padding(horizontal = 4.dp, vertical = 16.dp)) {
            Muted("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}")
            Muted(
                "Works through Zoho's own web page. Your hours and activity stay on this phone. " +
                    "Not made by or connected with Zoho."
            )
        }
    }

    if (confirmSignOut) ConfirmDialog(
        "Sign out of Zoho?",
        "Scheduled punches will fail until you sign in again. Your hours and activity are kept.",
        "Sign out",
        onDismiss = { confirmSignOut = false },
        icon = Icons.AutoMirrored.Rounded.Logout,
        destructive = true,
    ) {
        app.signOut()
        onMessage("Signed out")
    }
    if (editLocation) LocationDialog(app) { editLocation = false }
    if (editInterval) ChoiceDialog(
        "Read status every", listOf(1, 5, 10, 15, 30, 60), app.pollMinutes, ::minutes,
        onDismiss = { editInterval = false },
    ) { app.changePollMinutes(it) }
}

private fun minutes(m: Int) = if (m == 1) "1 minute" else "$m minutes"

/** Stays its own dialog: it validates as you type and may be left empty, which TextDialog does not allow. */
@Composable
private fun LocationDialog(app: AppState, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(app.location) }
    val problem = app.prefs.geolocationProblem(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Location sent to Zoho") },
        text = {
            Column {
                Text("PunchNotch never reads this phone's location. If Zoho asks for one, it gets what you enter here.")
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Latitude, longitude") },
                    isError = problem != null,
                    supportingText = { Text(problem ?: "Leave empty to decline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
            }
        },
        confirmButton = {
            Button(onClick = { app.changeLocation(text); onDismiss() }, enabled = problem == null) {
                Text("Save location")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Muted(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
