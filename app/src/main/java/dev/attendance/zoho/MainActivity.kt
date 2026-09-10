package dev.attendance.zoho

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.attendance.zoho.ui.AttendanceTheme
import dev.attendance.zoho.ui.AppState
import dev.attendance.zoho.ui.LogScreen
import dev.attendance.zoho.ui.ScheduleScreen
import dev.attendance.zoho.ui.SettingsScreen
import dev.attendance.zoho.ui.SetupScreen
import dev.attendance.zoho.ui.StatusScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Tab(
    val label: String,
    val filled: ImageVector,
    val outlined: ImageVector,
) {
    Status("Status", Icons.Filled.Today, Icons.Outlined.Today),
    Schedule("Schedule", Icons.Filled.Schedule, Icons.Outlined.Schedule),
    Log("Log", Icons.Filled.Article, Icons.Outlined.Article),
    Settings("Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {

    private lateinit var app: AppState

    /** Set when LoginActivity reports a successful sign-in. */
    private val signedIn = mutableStateOf(0)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val login =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // Re-read regardless of the result code: the user may have signed
            // in and then backed out of the screen.
            signedIn.value += 1
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        app = AppState(this)
        requestNotificationPermission()

        // Re-arm on launch: alarms do not survive an app update or a force
        // stop. Quiet, so routine launches do not fill the log.
        if (app.prefs.scheduleEnabled) PunchScheduler.schedule(this, quiet = true)

        setContent {
            AttendanceTheme(app.theme) {
                // The main UI is useless without a URL and a session, so a
                // first run goes through setup instead of showing errors.
                var setupDone by rememberSaveable { mutableStateOf(app.prefs.setupDone) }
                val scope = rememberCoroutineScope()

                // Any return from the login screen re-checks the session.
                LaunchedEffect(signedIn.value) {
                    if (signedIn.value > 0) app.refresh(scope)
                }

                if (setupDone) {
                    AppScaffold(app, this)
                } else {
                    SetupScreen(
                        app = app,
                        host = this,
                        scope = scope,
                        onSignIn = {
                            login.launch(Intent(this, LoginActivity::class.java))
                        },
                        onDone = { setupDone = true },
                    )
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun AppScaffold(app: AppState, host: MainActivity) {
    // Saveable: a rotation would otherwise drop you back on Status, and a
    // pending punch confirmation would vanish mid-decision. The tab is held
    // by name because an enum is not saveable by default.
    var tabName by rememberSaveable { mutableStateOf(Tab.Status.name) }
    val tab = Tab.valueOf(tabName)
    var pendingPunch by rememberSaveable { mutableStateOf<String?>(null) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun message(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    // Re-read on every resume, so returning to the app never shows a stale
    // state — acting on stale state could punch the wrong way.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) app.refresh(scope)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    // Keyed on observable state, so changing the interval in Settings
    // restarts the loop instead of leaving the old cadence running.
    LaunchedEffect(app.pollMinutes) {
        while (true) {
            delay(app.pollMinutes * 60_000L)
            app.refresh(scope)
        }
    }

    // Back returns to Status before it leaves the app.
    androidx.activity.compose.BackHandler(enabled = tab != Tab.Status) {
        tabName = Tab.Status.name
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.label) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
            )
        },
        bottomBar = {
            NavigationBar {
                for (t in Tab.entries) {
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tabName = t.name },
                        icon = {
                            // null: the label below already names the tab, so
                            // a description here would be announced twice.
                            Icon(if (tab == t) t.filled else t.outlined, null)
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        // Per-tab scroll state, so switching tabs does not carry one tab's
        // offset into another and leave it scrolled past its content.
        val scrollStates = Tab.entries.associateWith { rememberScrollState() }

        val content: @Composable () -> Unit = {
            Column(
                Modifier
                    .verticalScroll(scrollStates.getValue(tab))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                when (tab) {
                    Tab.Status -> StatusScreen(app, scope) { action ->
                        if (app.prefs.confirmBeforePunch) pendingPunch = action
                        else app.punch(scope, action) { message(it) }
                    }
                    Tab.Schedule -> ScheduleScreen(app, host, scope) { message(it) }
                    Tab.Log -> LogScreen(app) { message(it) }
                    Tab.Settings -> SettingsScreen(app, host) { message(it) }
                }
                // Clearance so the last control is never tight against the
                // navigation bar and stays comfortably tappable.
                Spacer(Modifier.height(40.dp))
            }
        }

        Box(Modifier.padding(padding)) {
            if (tab == Tab.Status) {
                // Pull only belongs where there is a live reading to refresh;
                // on the other tabs it would be a gesture with no meaning.
                //
                // The indicator is deliberately empty: the status card's
                // progress bar is the single busy indicator, and showing both
                // was two loaders for one operation. Passing an empty slot
                // rather than a permanently-false isRefreshing matters —
                // the default indicator has no state change to animate away
                // from, so its arrow stays on screen after the gesture ends.
                PullToRefreshBox(
                    isRefreshing = app.busy,
                    onRefresh = { app.refresh(scope) },
                    indicator = {},
                ) { content() }
            } else {
                content()
            }
        }
    }

    pendingPunch?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingPunch = null },
            title = { Text(if (action == "in") "Check in now?" else "Check out now?") },
            text = {
                Text(
                    "This records a real attendance punch in Zoho, the same as " +
                        "pressing the button on the site."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingPunch = null
                    app.punch(scope, action) { message(it) }
                }) { Text(if (action == "in") "Check in" else "Check out") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPunch = null }) { Text("Cancel") }
            },
        )
    }
}
