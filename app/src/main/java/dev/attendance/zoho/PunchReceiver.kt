package dev.attendance.zoho

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fires a scheduled punch, then re-arms the next one.
 *
 * A WebView needs a live process, so this uses goAsync() to hold the
 * broadcast open while the page loads and the click is verified. That budget
 * is finite (~10s nominally, in practice longer but not guaranteed), which is
 * a further reason scheduled punches on Android cannot be promised.
 */
class PunchReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL = "punches"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getStringExtra("action") ?: return
        val prefs = Prefs(context)
        val pending = goAsync()

        // The alarm fired, so it is no longer outstanding — whatever the
        // punch itself goes on to do. A retry re-sets this if one is needed.
        prefs.clearDueAt(action)

        CoroutineScope(Dispatchers.Main).launch {
            var retry = false
            try {
                val res = ZohoEngine(context).punch(action, prefs.zohoUrl)
                if (res.changed) {
                    prefs.log("INFO", "check-$action OK (${res.status})")
                    notify(context, "Checked $action", "Status: ${res.status}")
                } else {
                    prefs.log("INFO", "check-$action skipped — already ${res.state}")
                }
                // Record where this punch left us. Without it the next
                // status read sees a state it did not cause, concludes the
                // punch happened on Zoho's site, and logs a duplicate
                // alongside the entry just written above.
                prefs.lastSeenState = res.state
                // A scheduled punch may be the only read of the day, so the
                // history would otherwise miss days spent away from the app.
                History(context).record(res.state, "")
                prefs.retriesLeft = 0
            } catch (e: Exception) {
                // A transient failure (no network, sleeping radio) would
                // otherwise lose the punch until tomorrow, so try again
                // shortly instead of giving up.
                if (prefs.retriesLeft > 0) {
                    prefs.retriesLeft -= 1
                    retry = true
                    prefs.log("ERROR", "check-$action failed: ${e.message}")
                } else {
                    prefs.log(
                        "ERROR",
                        "check-$action failed, no retries left: ${e.message}"
                    )
                    notify(
                        context,
                        "Check-$action failed",
                        "Gave up after ${PunchScheduler.MAX_RETRIES} attempts. " +
                            "Punch manually."
                    )
                }
            } finally {
                if (retry) {
                    PunchScheduler.scheduleRetry(context, action)
                } else {
                    // Re-arm regardless: a one-shot exact alarm does not
                    // repeat. Quiet: the outcome is already logged above.
                    prefs.retriesLeft = PunchScheduler.MAX_RETRIES
                    PunchScheduler.schedule(context, quiet = true)
                }
                pending.finish()
            }
        }
    }

    private fun notify(context: Context, title: String, body: String) {
        // Honour the notifications setting here too, not just in the UI.
        if (!Prefs(context).notify) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Punches", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(context)
        }

        nm.notify(
            title.hashCode(),
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setAutoCancel(true)
                .build()
        )
    }
}

/** Re-arms alarms after a reboot, which clears all of them. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = Prefs(context)

        // Nothing to re-arm, and nothing worth logging.
        if (!prefs.scheduleEnabled) return

        // schedule() already logs the times it arms, which says more than a
        // bare "re-armed" line. Logging both duplicated every boot, and the
        // emulator replays BOOT_COMPLETED on each reinstall.
        PunchScheduler.schedule(context)
    }
}
