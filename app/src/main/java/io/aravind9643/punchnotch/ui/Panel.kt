package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Screens stop widening here, so tablets get margins, not stretched rows. */
val MaxContentWidth = 600.dp

/** App-specific content on a card, coloured like the library's rows. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** A custom row in a segmented group; [index] and [count] round the group's ends, like ActionRow. */
@Composable
fun Segment(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val outer = 20.dp
    val inner = 4.dp
    Surface(
        shape = RoundedCornerShape(
            topStart = if (index == 0) outer else inner, topEnd = if (index == 0) outer else inner,
            bottomStart = if (index == count - 1) outer else inner, bottomEnd = if (index == count - 1) outer else inner,
        ),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** Rows of a segmented group sit this far apart. */
val SegmentGap = 2.dp
/** Something that needs the user, with at most one thing to do about it. */
@Composable
fun Notice(
    title: String,
    body: String,
    icon: ImageVector,
    error: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val extra = extraColors()
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else extra.onNotice
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (error) MaterialTheme.colorScheme.errorContainer else extra.notice,
        contentColor = content,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                if (action != null) {
                    TextButton(
                        onClick = onAction,
                        colors = ButtonDefaults.textButtonColors(contentColor = content),
                        contentPadding = PaddingValues(0.dp),
                    ) { Text(action) }
                }
            }
        }
    }
}
