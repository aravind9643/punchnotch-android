package io.aravind9643.punchnotch.app

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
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
import io.aravind9643.core.ui.components.CorePage
import io.aravind9643.core.ui.components.CoreTopBar
import io.aravind9643.core.ui.intro.Intro
import io.aravind9643.core.ui.motion.Appear
import io.aravind9643.core.ui.motion.PageSwitch
import io.aravind9643.core.update.UpdateDialog
import io.aravind9643.punchnotch.feature.history.HistoryScreen
import io.aravind9643.punchnotch.feature.intro.introPages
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
    var touring by rememberSaveable { mutableStateOf(app.intro.shouldShow) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Re-read on every resume, including the return from signing in: acting
    // on a stale status could punch the wrong way. Before the first sign-in
    // there is no page to read.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (app.prefs.zohoUrl.isNotBlank()) app.refresh(scope)
    }
    // Once per launch, quietly: a found update waits on Today as a card.
    app.updater?.let { updater -> LaunchedEffect(updater) { updater.check() } }

    CompositionLocalProvider(Local24Hour provides DateFormat.is24HourFormat(LocalContext.current)) {
        // The tour comes first, then signing in if that hasn't happened, then the app.
        if (touring) Intro(introPages(app, context, onNotify), onFinish = {
            app.intro.markSeen()
            touring = false
        })
        else if (setupDone) Main(app, onSignIn, onNotify, start) { touring = true }
        else SetupScreen(app, scope, onSignIn, onNotify) { setupDone = true }
    }
}

@Composable
private fun Main(app: AppState, onSignIn: () -> Unit, onNotify: () -> Unit, start: Screen, onTour: () -> Unit) {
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

    // Settings is a page of its own on top of the tabs, so it gets CorePage's pinned bar.
    Box(Modifier.fillMaxSize()) {
        PageSwitch(screen == Screen.Settings, { if (it) 1 else 0 }) { settings ->
            if (settings) CorePage("Settings", onBack = { name = Screen.Today.name }) { padding ->
                Page(Modifier.padding(padding)) { SettingsScreen(app, onSignIn, onNotify, onTour, ::message) }
            } else Scaffold(
                topBar = { Header(app, screen) { name = Screen.Settings.name } },
                bottomBar = {
                    Column {
                        Appear(draft.takeIf { screen == Screen.Schedule && it.dirty }) { SaveBar(app, it, ::message) }
                        NavigationBar {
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
                    when (page) {
                        // The card already shows progress, so the pull adds no spinner.
                        Screen.Today -> PullToRefreshBox(app.busy, { app.refresh(scope) }, indicator = {}) {
                            Page {
                                TodayScreen(
                                    app, scope, onSignIn,
                                    onPunch = { if (app.confirmPunch) asking = it else punch(it) },
                                    onOpenSchedule = { name = Screen.Schedule.name },
                                    onOpenHistory = { name = Screen.History.name },
                                )
                            }
                        }
                        Screen.Schedule -> Page {
                            ScheduleScreen(app, draft, scope, onEnabled = { if (app.notify) onNotify() }, ::message)
                        }
                        Screen.History -> Page { HistoryScreen(app, ::message) }
                        Screen.Settings -> Unit
                    }
                }
            }
        }
        if (screen == Screen.Settings) SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }

    // Offered after a check from Settings; on Today a found update shows as a card instead.
    if (screen == Screen.Settings) app.updater?.let { updater -> UpdateDialog(updater, updater.state.collectAsState().value) }

    asking?.let { action ->
        ConfirmDialog(
            "Check $action now?",
            "This is recorded in Zoho straight away, and can't be undone from here.",
            "Check $action",
            onDismiss = { asking = null },
            icon = if (action == "in") Icons.AutoMirrored.Rounded.Login else Icons.AutoMirrored.Rounded.Logout,
        ) { punch(action) }
    }
}

/** A scrolling column that stops widening at [MaxContentWidth]. */
@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            content = content,
        )
    }
}

@Composable
private fun Header(app: AppState, screen: Screen, onSettings: () -> Unit) {
    val first = app.employeeName.substringBefore(' ')
    CoreTopBar(
        if (screen == Screen.Today && first.isNotBlank()) "Today, $first" else screen.title,
        subtitle = if (screen == Screen.Today) longDate(today()) else null,
    ) {
        IconButton(onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
    }
}
