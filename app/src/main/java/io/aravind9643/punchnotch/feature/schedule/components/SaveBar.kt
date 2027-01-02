package io.aravind9643.punchnotch.feature.schedule.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.punchnotch.app.AppState
import io.aravind9643.punchnotch.feature.schedule.ScheduleDraft
import io.aravind9643.punchnotch.feature.schedule.describe
import io.aravind9643.punchnotch.ui.Local24Hour

/** Shown over the navigation bar while there are unsaved edits. */
@Composable
fun SaveBar(app: AppState, draft: ScheduleDraft, onMessage: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                draft.problem ?: describe(draft.value, Local24Hour.current),
                style = MaterialTheme.typography.bodyMedium,
                color = if (draft.problem != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = draft::reset, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Discard") }
                Button(
                    onClick = {
                        if (draft.save(context, app.schedule.enabled, onMessage)) onMessage("Schedule saved")
                    },
                    enabled = draft.problem == null,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Save changes") }
            }
        }
    }
}
