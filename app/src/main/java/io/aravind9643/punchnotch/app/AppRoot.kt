package io.aravind9643.punchnotch.app

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.CoreTopBar
import io.aravind9643.core.ui.motion.Appear
import io.aravind9643.core.ui.motion.PageSwitch
import io.aravind9643.core.update.UpdateDialog
import io.aravind9643.punchnotch.data.local.History
import io.aravind9643.punchnotch.feature.history.HistoryScreen
import io.aravind9643.punchnotch.feature.schedule.ScheduleDraft
import io.aravind9643.punchnotch.feature.schedule.ScheduleScreen
import io.aravind9643.punchnotch.feature.schedule.components.SaveBar
import io.aravind9643.punchnotch.feature.settings.SettingsScreen
import io.aravind9643.punchnotch.feature.setup.SetupScreen
import io.aravind9643.punchnotch.feature.today.TodayScreen
import io.aravind9643.punchnotch.ui.Local24Hour
import io.aravind9643.punchnotch.ui.MaxContentWidth
import io.aravind9643.punchnotch.util.longDate
import io.aravind9643.punchnotch.util.today
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Screen(val title: String, val icon: ImageVector) {
    Today("Today", Icons.Rounded.Today),
    Schedule("Schedule", Icons.Rounded.Alarm),
    History("History", Icons.Rounded.BarChart),
    Settings("Settings", Icons.Rounded.Settings),
}

@Composable
fun AppRoot(app: AppState, onSignIn: () -> Unit, onNotify: () -> Unit, start: Screen = Screen.Today) {
    var setupDone by rememberSaveable { mutableStateOf(app.prefs.setupDone) }
    val scope = rememberCoroutineScope()

    // Re-read on every resume, including the return from signing in: acting
    // on a stale status could punch the wrong way. Before the first sign-in
    // there is no page to read.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (app.prefs.zohoUrl.isNotBlank()) app.refresh(scope)
    }

    CompositionLocalProvider(Local24Hour provides DateFormat.is24HourFormat(LocalContext.current)) {
        if (setupDone) Main(app, onSignIn, onNotify, start)
        else SetupScreen(app, scope, onSignIn, onNotify) { setupDone = true }
        app.updater?.let { updater -> UpdateDialog(updater, updater.state.collectAsState().value) }
    }
}

@Composable
private fun Main(app: AppState, onSignIn: () -> Unit, onNotify: () -> Unit, start: Screen) {
    var name by rememberSaveable { mutableStateOf(start.name) }
    val screen = Screen.valueOf(name)
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val draft = remember { ScheduleDraft(app) }

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current

    fun message(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }
    fun punch(action: String) = app.punch(scope, action) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        message(it)
    }

    LaunchedEffect(app.pollMinutes) {
        while (true) {
            delay(app.pollMinutes * 60_000L)
            app.refresh(scope)
        }
    }
    BackHandler(screen != Screen.Today) { name = Screen.Today.name }

    Scaffold(
        topBar = { Header(app, screen, { name = Screen.Today.name }) { name = Screen.Settings.name } },
        bottomBar = {
            Column {
                Appear(draft.takeIf { screen == Screen.Schedule && it.dirty }) { SaveBar(app, it, ::message) }
                if (screen != Screen.Settings) NavigationBar {
                    for (s in Screen.entries - Screen.Settings) NavigationBarItem(
                        selected = s == screen,
                        onClick = { name = s.name },
                        icon = { Icon(s.icon, null) },
                        label = { Text(s.title) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        // Each page keeps its own scroll position across switches.
        PageSwitch(screen, Screen::ordinal, Modifier.padding(padding)) { page ->
            val body: @Composable () -> Unit = {
                Box(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)
                    ) {
                        when (page) {
                            Screen.Today -> TodayScreen(
                                app, scope, onSignIn,
                                onPunch = { if (app.confirmPunch) asking = it else punch(it) },
                                onOpenSchedule = { name = Screen.Schedule.name },
                                onOpenHistory = { name = Screen.History.name },
                            )
                            Screen.Schedule -> ScheduleScreen(
                                app, draft, scope, onEnabled = { if (app.notify) onNotify() }, ::message,
                            )
                            Screen.History -> HistoryScreen(app, ::message)
                            Screen.Settings -> SettingsScreen(app, onSignIn, onNotify, ::message)
                        }
                    }
                }
            }
            // The card already shows progress, so the pull adds no spinner.
            if (page == Screen.Today) PullToRefreshBox(app.busy, { app.refresh(scope) }, indicator = {}) { body() }
            else body()
        }
    }

    asking?.let { action ->
        ConfirmDialog(
            "Check $action now?",
            "This is recorded in Zoho straight away, and can't be undone from here.",
            "Check $action",
            onDismiss = { asking = null },
        ) { punch(action) }
    }
}

@Composable
private fun Header(app: AppState, screen: Screen, onBack: () -> Unit, onSettings: () -> Unit) {
    val first = app.employeeName.substringBefore(' ')
    CoreTopBar(
        if (screen == Screen.Today && first.isNotBlank()) "Today, $first" else screen.title,
        subtitle = if (screen == Screen.Today) longDate(today()) else null,
        onBack = onBack.takeIf { screen == Screen.Settings },
    ) {
        if (screen != Screen.Settings) IconButton(onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
    }
}
