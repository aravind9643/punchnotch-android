package dev.attendance.zoho.ui

import android.app.Activity
import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.attendance.zoho.LoginActivity

@Composable
fun SettingsScreen(app: AppState, host: Activity, onMessage: (String) -> Unit) {
    val prefs = app.prefs

    // Detected at sign-in, so this is display-only and tracks the pref.
    val url = prefs.zohoUrl
    var geo by remember { mutableStateOf(prefs.geolocation) }
    var notify by remember { mutableStateOf(prefs.notify) }
    var confirm by remember { mutableStateOf(prefs.confirmBeforePunch) }
    var seconds by remember { mutableStateOf(prefs.showSeconds) }
    var showSignOut by remember { mutableStateOf(false) }

    val geoProblem = prefs.geolocationProblem(geo)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {

        // ---- connection
        Group("Connection") {
            // The URL is detected at sign-in rather than typed, so it is
            // shown for confirmation instead of being an editable field —
            // a hand-edited address is a good way to break every read.
            FieldLabel("Attendance page")
            Text(
                url.ifBlank { "Not detected yet." },
                style = MaterialTheme.typography.bodySmall,
                color = if (url.isBlank()) StatusColors.warnColor()
                        else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Detected automatically when you sign in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = geo,
                onValueChange = { geo = it },
                label = { Text("Location to report") },
                placeholder = { Text("17.3850,78.4867") },
                isError = geoProblem != null,
                supportingText = {
                    Text(
                        geoProblem
                            ?: if (geo.isBlank())
                                "Blank denies location, and Zoho takes its " +
                                    "no-location path. Either way it never " +
                                    "waits on a prompt."
                            else "Reported to Zoho exactly as entered. Your " +
                                    "device is never asked where it is.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))
            val geoDirty = geo.trim() != prefs.geolocation
            Button(
                onClick = {
                    prefs.geolocation = geo
                    onMessage("Location saved.")
                },
                enabled = geoDirty && geoProblem == null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (geoDirty) "Save location" else "Saved") }
        }

        // ---- behaviour
        Group("Behaviour") {
            Text(
                "These apply straight away.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            FieldLabel("Auto-refresh")
            Stepper(
                if (app.pollMinutes == 1) "Every minute"
                else "Every ${app.pollMinutes} minutes",
            ) { d ->
                // Via AppState, so the running poll loop picks up the change.
                app.changePollMinutes(app.pollMinutes + d)
            }
            Text(
                "How often the status is re-read while the app is open.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
            )

            Toggle(
                "Notifications",
                "Tell me the result of a scheduled punch.",
                notify,
            ) { notify = it; prefs.notify = it }

            Toggle(
                "Confirm before punching",
                "Ask before a manual check-in or check-out.",
                confirm,
            ) { confirm = it; prefs.confirmBeforePunch = it }

            Toggle(
                "Show seconds",
                "Include seconds in the worked-time counter.",
                seconds,
            ) { seconds = it; prefs.showSeconds = it }

            Spacer(Modifier.height(10.dp))
            FieldLabel("Appearance")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val options = listOf(
                    "system" to "System",
                    "light" to "Light",
                    "dark" to "Dark",
                )
                options.forEachIndexed { i, (value, label) ->
                    SegmentedButton(
                        selected = app.theme == value,
                        onClick = { app.changeTheme(value) },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        icon = {},
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // ---- reliability
        Group("Reliability") {
            Text(
                "Scheduled punches use an exact alarm, which Doze and vendor " +
                    "battery managers can still delay or drop. Exempting the " +
                    "app from battery optimisation is the one setting that " +
                    "measurably helps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { openBatterySettings(host) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Battery optimisation settings") }
        }

        // ---- session
        Group("Session") {
            Text(
                "The app signs in through Zoho's own page and reuses that " +
                    "session. Sign in again if the status says the session " +
                    "expired.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = { host.startActivity(Intent(host, LoginActivity::class.java)) },
                    modifier = Modifier.weight(1f),
                ) { Text("Sign in") }
                OutlinedButton(
                    onClick = { showSignOut = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.weight(1f),
                ) { Text("Sign out") }
            }
        }

        // ---- about
        Group("About") {
            AboutRow("Employee", app.employeeId.ifBlank { "—" })
            AboutRow("Name", app.employeeName.ifBlank { "—" })
            AboutRow("Role", app.role.ifBlank { "—" })
            AboutRow("Version", versionName(host))
            Spacer(Modifier.height(8.dp))
            Text(
                "Punches are made by driving the Zoho page itself in a hidden " +
                    "WebView — no private API, and nothing is sent anywhere else.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            title = { Text("Sign out?") },
            text = {
                Text(
                    "Cookies and site data are cleared. Scheduled punches will " +
                        "fail until you sign in again."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSignOut = false
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                    prefs.log("INFO", "signed out — session cleared")
                    app.noteLogChanged()
                    onMessage("Signed out.")
                }) { Text("Sign out") }
            },
            dismissButton = {
                TextButton(onClick = { showSignOut = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            SectionLabel(title)
            content()
        }
    }
}

@Composable
private fun Toggle(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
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

@Composable
private fun AboutRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun versionName(host: Activity): String = runCatching {
    host.packageManager.getPackageInfo(host.packageName, 0).versionName ?: "—"
}.getOrDefault("—")
