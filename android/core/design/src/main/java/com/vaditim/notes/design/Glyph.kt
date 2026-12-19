package com.vaditim.notes.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object Glyphs {
    private val cache = HashMap<String, Path>()

    fun path(name: String): Path = cache.getOrPut(name) {
        val data = when {
            Design.tokens.has("phone_glyphs.$name") -> Design.tokens.string("phone_glyphs.$name")
            Design.tokens.has("glyphs.$name") -> Design.tokens.string("glyphs.$name")
            else -> ""
        }
        PathParser().parsePathString(data).toPath().apply { fillType = PathFillType.EvenOdd }
    }

    fun isFilled(name: String): Boolean = style(name) == FILL

    fun strokeWidth(name: String): Float = style(name)?.toFloatOrNull() ?: STROKE

    private fun style(name: String): String? =
        if (Design.tokens.has("phone_glyph_styles.$name")) Design.tokens.string("phone_glyph_styles.$name") else null

    private const val FILL = "fill"

    const val GRID = 24f
    const val STROKE = 1.8f
}

@Composable
fun Glyph(name: String, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val path = Glyphs.path(name)
    val isFilled = Glyphs.isFilled(name)
    val width = Glyphs.strokeWidth(name)
    Canvas(modifier.size(size)) {
        val factor = this.size.minDimension / Glyphs.GRID
        scale(factor, factor, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (isFilled) drawPath(path, color) else drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
