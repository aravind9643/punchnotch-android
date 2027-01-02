package io.aravind9643.punchnotch.feature.history

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.data.model.Entry
import io.aravind9643.punchnotch.util.duration
import io.aravind9643.punchnotch.util.today

/** Hours first, since that is what gets asked for; the log is the evidence. */
fun exportText(app: AppState, entries: List<Entry>): String = buildString {
    appendLine("Attendance record, ${today()}")
    if (app.employeeName.isNotBlank()) appendLine("${app.employeeName} (${app.employeeId})")
    val days = app.history.days().take(60)
    if (days.isNotEmpty()) {
        appendLine("\nHours")
        for (d in days) {
            val span = "${d.firstIn ?: "--:--"} to ${d.lastOut ?: "--:--"}"
            appendLine("${d.date}  $span  ${d.hours?.let(::duration) ?: "-"}")
        }
        val worked = days.mapNotNull { it.hours }
        appendLine("Total ${duration(worked.sum())} over ${worked.size} days")
    }
    appendLine("\nActivity")
    for (e in entries.reversed()) appendLine(e.raw)
}
