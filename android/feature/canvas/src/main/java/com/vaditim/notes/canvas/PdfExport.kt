package com.vaditim.notes.canvas

import android.content.ContentValues
import android.content.Context
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.vaditim.notes.canvas.PageRenderer.drawPage
import com.vaditim.notes.vault.Page
import kotlin.math.roundToInt

object PdfExport {
    fun save(context: Context, name: String, page: Page, style: PaperStyle, measurer: TextMeasurer, imports: ImportPages? = null): String {
        imports?.loadAll(page)
        val extent = page.header.extent
        val pageWidth = extent.columns * PaperStyle.cellWidth
        val pageHeight = extent.rows * PaperStyle.cellHeight
        val points = Size(pageWidth * POINTS_PER_UNIT, pageHeight * POINTS_PER_UNIT)
        val document = PdfDocument()
        try {
            val info = PdfDocument.PageInfo.Builder(points.width.roundToInt(), points.height.roundToInt(), 1).create()
            val sheet = document.startPage(info)
            val paths = HashMap<String, Path>()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(sheet.canvas), points) {
                scale(POINTS_PER_UNIT, POINTS_PER_UNIT, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                    drawPage(page, style, measurer, showGuides = false, pathCache = paths, imports = imports)
                }
            }
            document.finishPage(sheet)
            val file = "$name.pdf"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file)
                put(MediaStore.Downloads.MIME_TYPE, PDF_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Downloads cannot be written")
            resolver.openOutputStream(target)?.use { document.writeTo(it) } ?: error("Downloads cannot be written")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(target, values, null, null)
            return Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + "/" + file
        } finally {
            document.close()
        }
    }

    private const val POINTS_PER_UNIT = 72f / 25.4f
    private const val PDF_TYPE = "application/pdf"
    private const val FOLDER = "DIAMOND"
}
