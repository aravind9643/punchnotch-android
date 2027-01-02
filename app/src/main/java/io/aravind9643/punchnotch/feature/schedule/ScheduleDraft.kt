package io.aravind9643.punchnotch.feature.schedule

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.service.PunchScheduler
import io.aravind9643.punchnotch.util.openExactAlarmSettings

/** The edits in progress, held above the screen so the save bar can see them. */
class ScheduleDraft(private val app: AppState) {
    var value by mutableStateOf(app.schedule)
    val dirty get() = value.copy(enabled = app.schedule.enabled) != app.schedule
    val problem get() = problemWith(value)
    fun reset() { value = app.schedule }

    /** Saves and arms, or explains why it can't. Returns true when saved. */
    fun save(context: Context, enabled: Boolean, onMessage: (String) -> Unit): Boolean {
        problem?.let { if (enabled) { onMessage(it); return false } }
        if (enabled && !PunchScheduler.canScheduleExact(context)) {
            onMessage("Allow alarms for PunchNotch, then try again")
            openExactAlarmSettings(context)
            return false
        }
        app.saveSchedule(value.copy(enabled = enabled))
        reset()
        return true
    }
}
