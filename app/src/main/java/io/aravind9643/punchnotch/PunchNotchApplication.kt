package io.aravind9643.punchnotch

import android.app.Application
import android.content.Context
import io.aravind9643.core.ui.theme.ThemeMode
import io.aravind9643.core.ui.theme.ThemeSettings
import io.aravind9643.core.ui.theme.ThemeStore
import io.aravind9643.core.update.AppUpdater

/** Holds what there must be only one of: the look and the updater. */
class PunchNotchApplication : Application() {

    val themeStore by lazy { ThemeStore(this, legacyTheme(this)) }

    val updater by lazy {
        AppUpdater(this, "aravind9643/punchnotch-android", "PunchNotch", BuildConfig.VERSION_NAME)
    }
}

/** Older builds kept their own light/dark choice; carry it over so nobody loses it. */
fun legacyTheme(context: Context) = ThemeSettings(
    mode = when (context.getSharedPreferences("zoho", Context.MODE_PRIVATE).getString("theme", null)) {
        "light" -> ThemeMode.LIGHT
        "dark" -> ThemeMode.DARK
        else -> ThemeMode.SYSTEM
    },
)
