package io.aravind9643.punchnotch.feature.history

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.data.local.History
import io.aravind9643.punchnotch.ui.Span
import io.aravind9643.punchnotch.ui.spanOf
import io.aravind9643.punchnotch.util.today
import io.aravind9643.punchnotch.util.weekOf
import java.time.LocalDate

/** One week, ready to draw: each date with its record and worked stretch. */
class WeekData(
    val days: List<Triple<LocalDate, History.Day?, Span?>>,
    /** Still being worked, so it counts towards the total but not the average. */
    private val unfinished: LocalDate?,
) {
    private val worked = days.mapNotNull { it.second?.hours }
    val total = worked.sum()
    private val finished = days.filter { it.first != unfinished }.mapNotNull { it.second?.hours }
    val average = if (finished.isEmpty()) null else finished.sum() / finished.size

    companion object {
        fun of(app: AppState, day: LocalDate): WeekData {
            val byDate = app.history.days().associateBy { it.date }
            val running = today().takeIf { app.state == "in" }
            return WeekData(weekOf(day).map { d ->
                val row = byDate[d.toString()]
                Triple(d, row, spanOf(row, running = d == running))
            }, running)
        }
    }
}
