package io.aravind9643.punchnotch

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.aravind9643.core.ui.intro.IntroStore
import io.aravind9643.core.ui.theme.CoreTheme
import io.aravind9643.core.ui.theme.ThemeMode
import io.aravind9643.core.ui.theme.ThemeSettings
import io.aravind9643.punchnotch.app.AppRoot
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.app.Screen
import io.aravind9643.punchnotch.ui.DayRail
import io.aravind9643.punchnotch.ui.NotchedShape
import io.aravind9643.punchnotch.ui.Span
import io.aravind9643.punchnotch.ui.extraColors
import io.aravind9643.punchnotch.util.Clock
import io.aravind9643.punchnotch.util.today
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Renders every screen to app/build/screens; the README images come from here. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w411dp-h860dp-420dpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Before fun start() = setNow("2026-09-17T15:57:52")
    @After fun stop() { Clock.source = System::currentTimeMillis }

    private fun save(name: String) {
        compose.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun shoot(
        name: String, screen: Screen = Screen.Today, theme: ThemeMode = ThemeMode.LIGHT,
        zoho: FakeZoho = FakeZoho(), seeded: Boolean = true, toured: Boolean = true, before: () -> Unit = {},
    ) {
        val context = RuntimeEnvironment.getApplication()
        if (seeded) seed(context)
        if (toured) IntroStore(context).markSeen()
        val app = AppState(context, zoho)
        compose.setContent { CoreTheme(ThemeSettings(mode = theme)) { AppRoot(app, {}, {}, screen) } }
        compose.waitForIdle()
        before()
        save(name)
    }

    @Test fun today() = shoot("today")
    @Test fun todayDark() = shoot("today-dark", theme = ThemeMode.DARK)
    @Test fun todayOut() = shoot("today-out", zoho = FakeZoho("out", "00:00:00"))
    @Test fun todayError() = shoot("today-error", zoho = FakeZoho().apply { failure = Exception("Zoho's page could not be read.") })
    @Test @Config(fontScale = 1.8f) fun todayLargeText() = shoot("today-large-text")
    @Test @Config(qualifiers = "w320dp-h640dp-320dpi") fun todaySmall() = shoot("today-small")
    @Test @Config(qualifiers = "w800dp-h1100dp-240dpi") fun todayTablet() = shoot("today-tablet")
    @Test fun schedule() = shoot("schedule", Screen.Schedule)
    @Test @Config(qualifiers = "w411dp-h1300dp-420dpi")
    fun scheduleEditing() = shoot("schedule-editing", Screen.Schedule) { compose.onNodeWithText("Mon–Fri").performClick() }
    @Test @Config(qualifiers = "w320dp-h1300dp-320dpi", fontScale = 1.5f)
    fun scheduleSmall() = shoot("schedule-small", Screen.Schedule)
    @Test fun history() = shoot("history", Screen.History)
    @Test fun historyDark() = shoot("history-dark", Screen.History, ThemeMode.DARK)
    @Test fun activity() = shoot("activity", Screen.History) { compose.onNodeWithText("Activity").performClick() }
    @Test @Config(qualifiers = "w411dp-h1300dp-420dpi") fun settings() = shoot("settings", Screen.Settings)
    @Test fun welcome() = shoot("welcome", seeded = false)
    @Test fun intro() = shoot("intro", seeded = false, toured = false)
    @Test fun introTryIt() = shoot("intro-try-it", seeded = false, toured = false) {
        compose.onNode(hasText("Check in") and hasClickAction()).performClick()
    }

    @Test @Config(qualifiers = "w512dp-h512dp-mdpi")
    fun icon() {
        compose.setContent { Mark(Modifier.fillMaxSize(), 700) }
        save("icon")
    }

    @Composable
    private fun Mark(modifier: Modifier, size: Int) = Box(
        modifier.background(colorResource(R.color.ic_launcher_background)), Alignment.Center,
    ) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size.dp)) }

    @Test @Config(qualifiers = "w1024dp-h500dp-mdpi")
    fun featureGraphic() {
        compose.setContent {
            CoreTheme(ThemeSettings(mode = ThemeMode.LIGHT)) {
                Row(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 64.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("PunchNotch", fontSize = 68.sp, lineHeight = 76.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp)
                        Text("for Zoho", fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Check in and out of Zoho\nPeople from your phone.",
                            fontSize = 28.sp, lineHeight = 38.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    val extra = extraColors()
                    Surface(
                        shape = NotchedShape(36.dp, 26.dp, 70.dp), color = extra.hero, contentColor = extra.onHero,
                        modifier = Modifier.width(410.dp),
                    ) {
                        Column(Modifier.padding(34.dp)) {
                            Text("Checked in", fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
                            Text("6:42", fontSize = 104.sp, lineHeight = 116.sp, fontWeight = FontWeight.Bold, letterSpacing = (-4).sp, modifier = Modifier.padding(vertical = 10.dp))
                            DayRail(Span(555, 957), true, extra.onHero, extra.hero, extra.onHeroMuted)
                        }
                    }
                }
            }
        }
        save("feature-graphic")
    }
}
