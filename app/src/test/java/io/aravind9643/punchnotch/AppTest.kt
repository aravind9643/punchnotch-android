package io.aravind9643.punchnotch

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import io.aravind9643.core.ui.intro.IntroStore
import io.aravind9643.core.ui.theme.CoreTheme
import io.aravind9643.core.ui.theme.ThemeMode
import io.aravind9643.core.ui.theme.ThemeSettings
import io.aravind9643.punchnotch.app.AppRoot
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.app.Screen
import io.aravind9643.punchnotch.data.remote.ZohoEngine
import io.aravind9643.punchnotch.feature.login.LoginActivity
import io.aravind9643.punchnotch.util.Clock
import io.aravind9643.punchnotch.util.today
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Drives the real UI against a fake Zoho. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w411dp-h1600dp-420dpi")
class AppTest {
    @get:Rule val compose = createComposeRule()
    private val zoho = FakeZoho()
    private lateinit var app: AppState

    @Before fun start() {
        setNow("2026-09-17T15:57:52")
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }
    @After fun stop() { Clock.source = System::currentTimeMillis }

    private fun launch(seeded: Boolean = true, screen: Screen = Screen.Today, toured: Boolean = true, signIn: () -> Unit = {}) {
        if (toured) IntroStore(RuntimeEnvironment.getApplication()).markSeen()
        if (seeded) seed(RuntimeEnvironment.getApplication())
        app = AppState(RuntimeEnvironment.getApplication(), zoho)
        compose.setContent { CoreTheme(ThemeSettings(mode = ThemeMode.LIGHT)) { AppRoot(app, signIn, {}, screen) } }
        compose.waitForIdle()
    }

    @Test fun `check out asks first, then punches once`() {
        launch()
        compose.onNodeWithText("Checked in").assertExists()
        compose.onNode(hasText("Check out") and hasClickAction() and !hasText("Next scheduled")).performClick()
        compose.onNodeWithText("Check out now?").assertExists()
        assertTrue(zoho.punches.isEmpty())
        compose.onNode(hasText("Check out") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals(listOf("out"), zoho.punches)
        // The card and the confirmation message.
        compose.onAllNodesWithText("Checked out").assertCountEquals(2)
        // Logged once, not again as a punch made elsewhere.
        assertEquals(1, app.prefs.logLines().count { "check-out" in it && "[09-17" in it })
    }

    @Test fun `cancel does not punch`() {
        launch()
        compose.onNode(hasText("Check out") and hasClickAction() and !hasText("Next scheduled")).performClick()
        compose.onNodeWithText("Check out now?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(zoho.punches.isEmpty())
    }

    @Test fun `an unknown status offers no punch`() {
        zoho.failure = Exception("Zoho's page could not be read.")
        launch()
        compose.onNodeWithText("Status unknown").assertExists()
        compose.onNodeWithText("Try again").assertExists()
        // The "Next scheduled" card is tappable and also says "Check out".
        compose.onNode(hasText("Check out") and hasClickAction() and !hasText("Next scheduled")).assertDoesNotExist()
        compose.onNode(hasText("Check in") and hasClickAction() and !hasText("Next scheduled")).assertDoesNotExist()
    }

    @Test fun `signed out leads to sign-in`() {
        var opened = false
        zoho.failure = ZohoEngine.SessionExpired("x")
        launch { opened = true }
        compose.onNodeWithText("Sign in to Zoho").performClick()
        assertTrue(opened)
    }

    @Test fun `editing the schedule needs saving`() {
        launch(screen = Screen.Schedule)
        compose.onNodeWithText("Save changes").assertDoesNotExist()
        compose.onNodeWithText("Daily").performClick()
        assertEquals("days", app.schedule.mode)
        compose.onNodeWithText("Save changes").performClick()
        compose.waitForIdle()
        assertEquals("daily", app.schedule.mode)
        compose.onNodeWithText("Save changes").assertDoesNotExist()
    }

    @Test fun `schedule switch turns it off and keeps the times`() {
        launch(screen = Screen.Schedule)
        compose.onNodeWithText("Schedule is on").performClick()
        assertFalse(app.schedule.enabled)
        assertEquals("09:15", app.schedule.inTime)
        compose.onNodeWithText("Schedule is off").assertExists()
    }

    @Test fun `an unfinished day is left out of the average`() {
        launch(screen = Screen.History)
        compose.onNodeWithText("33h 20m").assertExists()
        compose.onNodeWithText("8h 52m").assertExists()
    }

    @Test fun `history pages back a week`() {
        launch(screen = Screen.History)
        compose.onNodeWithText("This week").assertExists()
        compose.onNodeWithContentDescription("Earlier week").performClick()
        compose.onNodeWithText("Last week").assertExists()
        compose.onNodeWithText("9:30 AM to 1:40 PM").assertExists()
    }

    @Test fun `activity filters to problems`() {
        launch(screen = Screen.History)
        compose.onNodeWithText("Activity").performClick()
        compose.onNodeWithText("Problems").performClick()
        compose.onNodeWithText("Check-in failed").assertExists()
        compose.onNodeWithText("By PunchNotch").assertDoesNotExist()
    }

    @Test fun `first run goes from welcome to today`() {
        launch(seeded = false)
        compose.onNodeWithText("Punch in without opening a browser").assertExists()
        // What LoginActivity does when it finds the punch button.
        app.prefs.zohoUrl = "https://people.zoho.example/x/zp#home/myspace"
        compose.onNodeWithText("Sign in to Zoho").performClick()
        compose.onNodeWithText("I've signed in, check again").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Go to today").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Today, Asha").assertExists()
        assertTrue(app.prefs.setupDone)
    }

    @Test fun `signing out clears the name and status`() {
        launch(screen = Screen.Settings)
        compose.onNodeWithText("Sign out").performClick()
        compose.onNode(hasText("Sign out") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals("unknown", app.state)
        compose.onNodeWithText("Asha Rao").assertDoesNotExist()
    }

    @Test fun `the tour shows on first launch, and not once finished`() {
        launch(toured = false)
        compose.onNodeWithText("One tap to punch").assertExists()
        compose.onNodeWithText("Skip").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("One tap to punch").assertDoesNotExist()
        compose.onNodeWithText("Checked in").assertExists()
        assertFalse(IntroStore(RuntimeEnvironment.getApplication()).shouldShow)
    }

    @Test fun `a finished tour stays away`() {
        launch()
        compose.onNodeWithText("One tap to punch").assertDoesNotExist()
        compose.onNodeWithText("Checked in").assertExists()
    }

    @Test fun `the practice card punches nothing`() {
        launch(toured = false)
        compose.onNode(hasText("Check in") and hasClickAction()).performClick()
        compose.onNodeWithText("Since 9:30 AM").assertExists()
        assertTrue(zoho.punches.isEmpty())
    }
}
