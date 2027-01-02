package io.aravind9643.punchnotch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
                    notify(context, "Checked $action", "Zoho now says: ${res.status}")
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
                        "Your attendance was not recorded. Open PunchNotch " +
                            "to punch it yourself."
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

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL, "Scheduled punches", NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        val builder = Notification.Builder(context, CHANNEL)

        nm.notify(
            title.hashCode(),
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.ic_launcher_background))
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, 0,
                        Intent(context, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_IMMUTABLE,
                    )
                )
                .setAutoCancel(true)
                .build()
        )
    }
}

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
