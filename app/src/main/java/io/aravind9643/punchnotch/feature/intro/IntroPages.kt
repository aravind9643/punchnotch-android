package io.aravind9643.punchnotch.feature.intro

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Tune
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SwitchRow
import io.aravind9643.core.ui.intro.IntroPage
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.feature.intro.components.PunchDemo
import io.aravind9643.punchnotch.util.batteryLimited
import io.aravind9643.punchnotch.util.openBatterySettings

/**
 * The tour: what the one button does (with a card to try), the schedule, the history, and then the two things
 * that keep scheduled punches reliable. Finishing leads on to signing in to Zoho when that hasn't happened yet.
 */
fun introPages(app: AppState, context: Context, onNotify: () -> Unit) = listOf(
    IntroPage(
        "One tap to punch",
        "PunchNotch shows whether Zoho has you in or out, and one button for the punch you need next. " +
            "Try it here; this card is only practice.",
        visual = { PunchDemo() },
    ),
    IntroPage(
        "Or let it punch for you",
        "Set a check-in time, a check-out time or both, pick the days, and add days off. " +
            "If a scheduled punch doesn't run, you'll hear about it.",
        icon = Icons.Rounded.Alarm,
    ),
    IntroPage(
        "Your hours, week by week",
        "Every day you work is drawn at the hours you were in, with totals and an average. " +
            "Punches made on Zoho's own site show up too.",
        icon = Icons.Rounded.BarChart,
    ),
    IntroPage(
        "Keep the schedule on time",
        "Android can hold back alarms to save battery. Let PunchNotch run freely, and let it tell you " +
            "when a punch lands or fails. Then sign in to Zoho on its own page; your password never reaches the app.",
        icon = Icons.Rounded.Tune,
        content = {
            SwitchRow(
                Icons.Rounded.Notifications, "Notify me", app.notify, 0, 2,
                subtitle = "When a scheduled punch lands or fails",
            ) {
                app.changeNotify(it)
                if (it) onNotify()
            }
            ActionRow(
                Icons.Rounded.BatterySaver, "Battery saving", 1, 2,
                subtitle = if (batteryLimited(context)) "On. Tap to let PunchNotch run freely."
                else "Off for PunchNotch. Alarms run reliably.",
            ) { openBatterySettings(context) }
        },
    ),
)
