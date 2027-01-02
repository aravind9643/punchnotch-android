package io.aravind9643.punchnotch.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.aravind9643.punchnotch.data.prefs.Prefs

/** Re-arms alarms after a reboot or an app update, which can clear them. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val prefs = Prefs(context)

        // Nothing to re-arm, and nothing worth logging.
        if (!prefs.scheduleEnabled) return

        // schedule() already logs the times it arms, which says more than a
        // bare "re-armed" line. Logging both duplicated every boot, and the
        // emulator replays BOOT_COMPLETED on each reinstall.
        PunchScheduler.schedule(context)
    }
}
