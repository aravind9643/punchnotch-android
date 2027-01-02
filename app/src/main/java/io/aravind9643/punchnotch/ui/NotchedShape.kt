package io.aravind9643.punchnotch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/** A card with a half-circle punched out of its right edge, like the logo. */
class NotchedShape(private val corner: Dp, private val notch: Dp, private val centreY: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { notch.toPx() }
        val y = with(density) { centreY.toPx() }
        val x = if (layoutDirection == LayoutDirection.Ltr) size.width else 0f
        val card = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(with(density) { corner.toPx() })))
        }
        val bite = Path().apply { addOval(Rect(Offset(x, y), r)) }
        return Outline.Generic(Path.combine(PathOperation.Difference, card, bite))
    }
}
