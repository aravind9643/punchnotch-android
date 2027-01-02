package io.aravind9643.punchnotch

import android.app.Application
import android.content.Context
import io.aravind9643.core.lock.AppLock
import io.aravind9643.core.ui.theme.ThemeMode
import io.aravind9643.core.ui.theme.ThemeSettings
import io.aravind9643.core.ui.theme.ThemeStore
import io.aravind9643.core.update.AppUpdater

/** Holds what there must be only one of: the look, the updater and the lock. */
class PunchNotchApplication : Application() {

    val themeStore by lazy { ThemeStore(this, legacyTheme(this)) }

    val updater by lazy {
        AppUpdater(this, "aravind9643/punchnotch-android", "PunchNotch", BuildConfig.VERSION_NAME)
    }

    /** Off until turned on in Settings: it guards a signed-in work account. */
    val lock by lazy { AppLock(this) }
}

/** Older builds kept their own light/dark choice; carry it over so nobody loses it. */
fun legacyTheme(context: Context) = ThemeSettings(
    mode = when (context.getSharedPreferences("zoho", Context.MODE_PRIVATE).getString("theme", null)) {
        "light" -> ThemeMode.LIGHT
        "dark" -> ThemeMode.DARK
        else -> ThemeMode.SYSTEM
    },
)
