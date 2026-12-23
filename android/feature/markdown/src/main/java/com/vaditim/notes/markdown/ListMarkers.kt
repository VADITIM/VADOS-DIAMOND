package com.vaditim.notes.markdown

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.vaditim.notes.design.Faces
import com.vaditim.notes.vault.BulletShape
import com.vaditim.notes.vault.ListLine
import com.vaditim.notes.vault.ListOutline

internal object ListMarkers {
    fun isDrawn(line: ListLine): Boolean = !line.isContinuation && (line.number == null || line.level > 0)

    fun DrawScope.drawMarkers(lines: List<ListLine>, shown: String, layout: TextLayoutResult, measurer: TextMeasurer, color: Color) {
        val text = layout.layoutInput.text.text
        if (text.length != shown.length) return
        val fontSize = layout.layoutInput.style.fontSize
        val em = fontSize.toPx()
        for (line in lines) {
            if (!isDrawn(line) || line.markerEnd > text.length || text[line.markerStart] != shown[line.markerStart]) continue
            val row = layout.getLineForOffset(line.markerStart)
            val baseline = layout.getLineBaseline(row)
            val left = layout.getBoundingBox(line.markerStart).left
            val right = layout.getBoundingBox(line.markerEnd - 1).right
            val number = line.number
            if (number == null) {
                drawBullet(BulletShape.ofLevel(line.level), Offset((left + right) / 2f, baseline - em * MIDDLE), em, color)
            } else {
                val numeral = ListOutline.numeral(number, line.level) + text[line.markerEnd - 1]
                val measured = measurer.measure(numeral, TextStyle(fontFamily = Faces.code, fontWeight = FontWeight.Bold, fontSize = fontSize, color = color), softWrap = false, maxLines = 1)
                drawText(measured, topLeft = Offset(maxOf(0f, right - measured.size.width), baseline - measured.firstBaseline))
            }
        }
    }

    private fun DrawScope.drawBullet(shape: BulletShape, center: Offset, em: Float, color: Color) {
        val line = em * OUTLINE
        val outline = Stroke(line, join = StrokeJoin.Round)
        when (shape) {
            BulletShape.FILLED_DOT -> drawCircle(color, em * DOT, center)
            BulletShape.OUTLINE_DOT -> drawCircle(color, em * DOT - line / 2f, center, style = outline)
            BulletShape.FILLED_SQUARE -> drawSquare(center, em * SQUARE, color, Fill)
            BulletShape.OUTLINE_SQUARE -> drawSquare(center, em * SQUARE - line, color, outline)
            BulletShape.FILLED_TRIANGLE -> drawPath(triangle(center, em * TRIANGLE), color)
            BulletShape.OUTLINE_TRIANGLE -> drawPath(triangle(center, em * TRIANGLE - line), color, style = outline)
        }
    }

    private fun DrawScope.drawSquare(center: Offset, side: Float, color: Color, style: DrawStyle) =
        drawRect(color, Offset(center.x - side / 2f, center.y - side / 2f), Size(side, side), style = style)

    private fun triangle(center: Offset, side: Float): Path = Path().apply {
        val half = side / 2f
        moveTo(center.x, center.y - half)
        lineTo(center.x + half, center.y + half)
        lineTo(center.x - half, center.y + half)
        close()
    }

    private const val MIDDLE = 0.32f
    private const val OUTLINE = 0.09f
    private const val DOT = 0.22f
    private const val SQUARE = 0.38f
    private const val TRIANGLE = 0.5f
}
