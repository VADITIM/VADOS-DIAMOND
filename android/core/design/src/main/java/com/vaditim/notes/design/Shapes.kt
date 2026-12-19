package com.vaditim.notes.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private const val EXPONENT = 5.0
private const val STEPS_PER_CORNER = 12
private const val EXTENT_PER_RADIUS = 1.8f

class SquircleShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val box = Rect(Offset.Zero, size)
        val radiusPixels = with(density) { radius.toPx() }
        if (radiusPixels <= 0f) return Outline.Rectangle(box)
        return Outline.Generic(squirclePath(box, radiusPixels))
    }
}

class SquircleRectShape(private val box: Rect, private val radiusPixels: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(squirclePath(box, radiusPixels))
}

fun squirclePath(box: Rect, radiusPixels: Float): Path {
    val path = Path()
    val extent = min(radiusPixels * EXTENT_PER_RADIUS, min(box.width, box.height) / 2f)
    if (extent <= 0f) {
        path.addRect(box)
        return path
    }
    addCorner(path, box.left + extent, box.top + extent, extent, PI, isFirst = true)
    addCorner(path, box.right - extent, box.top + extent, extent, 1.5 * PI, isFirst = false)
    addCorner(path, box.right - extent, box.bottom - extent, extent, 0.0, isFirst = false)
    addCorner(path, box.left + extent, box.bottom - extent, extent, 0.5 * PI, isFirst = false)
    path.close()
    return path
}

private fun addCorner(path: Path, centerX: Float, centerY: Float, extent: Float, startAngle: Double, isFirst: Boolean) {
    for (step in 0..STEPS_PER_CORNER) {
        val angle = startAngle + (PI / 2.0) * step / STEPS_PER_CORNER
        val x = centerX + extent * superellipse(cos(angle))
        val y = centerY + extent * superellipse(sin(angle))
        if (isFirst && step == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
}

private fun superellipse(value: Double): Float = (sign(value) * abs(value).pow(2.0 / EXPONENT)).toFloat()

object Shapes {
    val sheetRadius = 30.dp
    val sheet = SquircleShape(sheetRadius)
    val panel = SquircleShape(22.dp)
    val field = SquircleShape(18.dp)
    val row = RoundedCornerShape(12.dp)
    val capsule = RoundedCornerShape(percent = 50)
}
