package io.aravind9643.punchnotch

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.aravind9643.core.ui.theme.CoreTheme
import io.aravind9643.core.ui.theme.isDark
import io.aravind9643.punchnotch.app.AppRoot
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.feature.login.LoginActivity
import io.aravind9643.punchnotch.service.PunchScheduler

class MainActivity : ComponentActivity() {

    private val notifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = AppState(this)

        // Alarms do not survive a force stop. Quiet, so routine launches do
        // not fill the log.
        if (app.prefs.scheduleEnabled) PunchScheduler.schedule(this, quiet = true)

        setContent {
            val settings by app.themeStore.settings.collectAsState()
            val dark = isDark(settings.mode)
            // The status bar icons have to follow the app's theme, which can
            // differ from the phone's.
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            CoreTheme(settings) {
                AppRoot(
                    app,
                    onSignIn = { startActivity(Intent(this, LoginActivity::class.java)) },
                    onNotify = ::askToNotify,
                )
            }
        }
    }

    /** Asked when notifications become useful, not on first launch. */
    private fun askToNotify() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
