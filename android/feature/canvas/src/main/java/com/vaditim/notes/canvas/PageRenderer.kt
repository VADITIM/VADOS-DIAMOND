package com.vaditim.notes.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Faces
import com.vaditim.notes.vault.Element
import com.vaditim.notes.vault.ElementType
import com.vaditim.notes.vault.Layer
import com.vaditim.notes.vault.Page
import com.vaditim.notes.vault.Point
import com.vaditim.notes.vault.Tool

object PageRenderer {
    fun strokePath(points: List<Point>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].x.toFloat(), points[0].y.toFloat())
        if (points.size == 1) {
            path.lineTo(points[0].x.toFloat(), points[0].y.toFloat())
            return path
        }
        for (index in 1 until points.size - 1) {
            val control = points[index]
            val next = points[index + 1]
            path.quadraticTo(control.x.toFloat(), control.y.toFloat(), ((control.x + next.x) / 2).toFloat(), ((control.y + next.y) / 2).toFloat())
        }
        val last = points.last()
        path.lineTo(last.x.toFloat(), last.y.toFloat())
        return path
    }

    fun DrawScope.drawPage(page: Page, style: PaperStyle, measurer: TextMeasurer, showGuides: Boolean, pathCache: MutableMap<String, Path>, imports: ImportPages? = null) {
        val extent = page.header.extent
        val width = extent.columns * PaperStyle.cellWidth
        val height = extent.rows * PaperStyle.cellHeight
        val paper = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(0f, 0f, width, height), CornerRadius(PaperStyle.cornerRadius))) }
        drawPath(paper, style.paper)
        clipPath(paper) {
            if (showGuides) drawGuides(width, height, style.guide)
            for (column in 1 until extent.columns) {
                val x = column * PaperStyle.cellWidth
                drawLine(style.cellBoundary, Offset(x, 0f), Offset(x, height), strokeWidth = CELL_LINE)
            }
            for (row in 1 until extent.rows) {
                val y = row * PaperStyle.cellHeight
                drawLine(style.cellBoundary, Offset(0f, y), Offset(width, y), strokeWidth = CELL_LINE)
            }
            val live = page.liveElements
            if (imports != null) live.filter { it.type == ElementType.IMPORT_PAGE }.forEach { drawImport(it, imports, style) }
            val markers = live.filter { it.layer == Layer.MARKER }
            if (markers.isNotEmpty()) {
                drawIntoCanvas { canvas -> canvas.saveLayer(Rect(0f, 0f, width, height), Paint().apply { alpha = InkTools.opacity(Tool.MARKER) }) }
                markers.forEach { drawStroke(it, style, pathCache, opacity = 1f) }
                drawIntoCanvas { canvas -> canvas.restore() }
            }
            live.filter { it.layer == Layer.INK }.forEach { drawStroke(it, style, pathCache, opacity = it.tool?.let(InkTools::opacity) ?: 1f) }
            live.filter { it.type == ElementType.TEXT }.forEach { drawTextBlock(it, style, measurer) }
        }
    }

    fun DrawScope.drawLive(points: List<Point>, tool: Tool, colorHex: String, style: PaperStyle) {
        if (points.isEmpty()) return
        val color = InkTools.displayed(colorHex, style.isDark)
        drawPath(strokePath(points), color, alpha = InkTools.opacity(tool), style = Stroke(InkTools.width(tool).toFloat(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun DrawScope.drawImport(element: Element, imports: ImportPages, style: PaperStyle) {
        val image = imports.bitmap(element) ?: return
        val placement = element.placement ?: return
        val origin = Offset(placement.x.toFloat(), placement.y.toFloat())
        val factor = (placement.scale / ImportPages.PIXELS_PER_MILLIMETRE).toFloat()
        val filter = if (element.inverted == true) ColorFilter.colorMatrix(INVERSION) else null
        scale(factor, factor, pivot = origin) { drawImage(image, topLeft = origin, colorFilter = filter) }
    }

    private val INVERSION = ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))

    private fun DrawScope.drawStroke(element: Element, style: PaperStyle, pathCache: MutableMap<String, Path>, opacity: Float) {
        val points = element.points ?: return
        val path = pathCache.getOrPut(element.id) { strokePath(points) }
        val color = InkTools.displayed(element.color ?: DEFAULT_INK, style.isDark)
        drawPath(path, color, alpha = opacity, style = Stroke((element.width ?: DEFAULT_WIDTH).toFloat(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun DrawScope.drawTextBlock(element: Element, style: PaperStyle, measurer: TextMeasurer) {
        val box = element.box ?: return
        val content = element.content ?: return
        val fontSize = (element.fontSize ?: DEFAULT_FONT).toFloat()
        val result = measurer.measure(
            content,
            TextStyle(fontFamily = Faces.mono, fontSize = (fontSize / density / fontScale).sp, color = InkTools.displayed(element.color ?: DEFAULT_INK, style.isDark)),
            constraints = Constraints(maxWidth = box.width.toFloat().coerceAtLeast(1f).toInt().coerceAtLeast(1)),
        )
        drawText(result, topLeft = Offset(box.x.toFloat(), box.y.toFloat()))
    }

    private fun DrawScope.drawGuides(width: Float, height: Float, color: Color) {
        val spacing = PaperStyle.gridSpacing
        var x = spacing
        while (x < width) {
            drawLine(color, Offset(x, 0f), Offset(x, height), strokeWidth = GUIDE_LINE)
            x += spacing
        }
        var y = spacing
        while (y < height) {
            drawLine(color, Offset(0f, y), Offset(width, y), strokeWidth = GUIDE_LINE)
            y += spacing
        }
    }

    fun pageSize(page: Page): Size = Size(page.header.extent.columns * PaperStyle.cellWidth, page.header.extent.rows * PaperStyle.cellHeight)

    private const val GUIDE_LINE = 0.15f
    private const val CELL_LINE = 0.5f
    private const val DEFAULT_INK = "#1A1A1A"
    private const val DEFAULT_WIDTH = 0.5
    private const val DEFAULT_FONT = 4.2
}
