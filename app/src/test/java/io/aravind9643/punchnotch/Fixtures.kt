package io.aravind9643.punchnotch

import android.content.Context
import io.aravind9643.punchnotch.data.remote.AttendanceSource
import io.aravind9643.punchnotch.data.remote.ZohoEngine
import io.aravind9643.punchnotch.util.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import org.json.JSONArray
import org.json.JSONObject

/** Stands in for Zoho: holds a state and flips it when punched. */
class FakeZoho(var state: String = "in", var worked: String = "06:42:18") : AttendanceSource {
    var failure: Exception? = null
    val punches = mutableListOf<String>()

    override suspend fun readStatus(url: String): ZohoEngine.Status {
        failure?.let { throw it }
        return ZohoEngine.Status(
            state, if (state == "in") "Office In" else "Out", worked, "1042", "Asha Rao", "Product Designer",
        )
    }

    override suspend fun punch(action: String, url: String): ZohoEngine.PunchResult {
        failure?.let { throw it }
        punches += action
        val changed = state != action
        state = action
        return ZohoEngine.PunchResult(changed, action, if (action == "in") "Office In" else "Out")
    }
}

fun millis(iso: String): Long =
    LocalDateTime.parse(iso).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun setNow(iso: String) { Clock.source = { millis(iso) } }
fun dateAt(iso: String) = Date(millis(iso))

/** Two weeks of ordinary days before Thursday 17 September 2026. */
fun seed(context: Context) {
    val rows = listOf(
        listOf("2026-09-16", "09:21", "18:54", 9 * 3600 + 5 * 60),
        listOf("2026-09-15", "10:02", "19:40", 9 * 3600 + 2 * 60),
        listOf("2026-09-14", "09:08", "18:12", 8 * 3600 + 31 * 60),
        listOf("2026-09-12", "09:30", "13:40", 4 * 3600 + 10 * 60),
        listOf("2026-09-11", "09:12", "18:45", 8 * 3600 + 58 * 60),
        listOf("2026-09-10", "09:46", "19:31", 9 * 3600 + 11 * 60),
    )
    val days = JSONArray()
    for ((d, i, o, w) in rows) days.put(JSONObject().put("d", d).put("i", i).put("o", o).put("w", w).put("s", "out"))
    context.getSharedPreferences("zoho", Context.MODE_PRIVATE).edit()
        .putString("history", days.toString())
        .putString("zohoUrl", "https://people.zoho.example/acme/zp#home/myspace/overview-actionlist")
        .putBoolean("setupDone", true)
        .putBoolean("scheduleEnabled", true)
        .putString("inTime", "09:15").putString("outTime", "18:30")
        .putString("lastSeenState", "in")
        .putStringSet("skipDates", setOf("2026-09-25"))
        .putString("log", """
            [09-15 10:02:11] INFO check-in seen — punched elsewhere
            [09-15 19:40:03] INFO check-out OK (Out)
            [09-16 09:15:40] ERROR check-in failed: Not signed in, or the page did not load.
            [09-16 09:21:09] INFO check-in OK (Office In)
            [09-16 18:30:22] INFO skipping 2026-09-25
            [09-16 18:54:30] INFO check-out OK (Out)
            [09-17 09:15:34] INFO check-in OK (Office In)
        """.trimIndent())
        .commit()
}
