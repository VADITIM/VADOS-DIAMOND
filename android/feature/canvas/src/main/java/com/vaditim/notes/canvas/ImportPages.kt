package com.vaditim.notes.canvas

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vaditim.notes.vault.Element
import com.vaditim.notes.vault.ElementType
import com.vaditim.notes.vault.Page
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.roundToInt

class ImportPages(private val assets: File) {
    private val bitmaps = mutableStateMapOf<String, ImageBitmap>()
    private val requested = HashSet<String>()
    private val renderer = Executors.newSingleThreadExecutor { Thread(it, "import-pages").apply { isDaemon = true } }

    fun bitmap(element: Element): ImageBitmap? {
        val key = key(element) ?: return null
        val ready = bitmaps[key]
        if (ready != null) return ready
        val start = synchronized(requested) { requested.add(key) }
        if (start) renderer.execute { render(element, key)?.let { bitmaps[key] = it } }
        return null
    }

    fun loadAll(page: Page) {
        page.liveElements.filter { it.type == ElementType.IMPORT_PAGE }.forEach { element ->
            val key = key(element) ?: return@forEach
            if (bitmaps[key] == null) render(element, key)?.let { bitmaps[key] = it }
        }
    }

    private fun key(element: Element): String? {
        val asset = element.asset ?: return null
        return asset.substringAfter(':') + "#" + (element.sourcePage ?: 0)
    }

    private fun render(element: Element, key: String): ImageBitmap? {
        val file = File(assets, key.substringBefore('#'))
        if (!file.isFile) return null
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { document ->
                    val index = (element.sourcePage ?: 0).coerceIn(0, document.pageCount - 1)
                    document.openPage(index).use { page ->
                        val size = element.sourceSizeMillimetres
                        val width = ceil((size?.getOrNull(0) ?: (page.width * MILLIMETRES_PER_POINT)) * PIXELS_PER_MILLIMETRE).roundToInt().coerceIn(1, MAXIMUM_SIDE)
                        val height = (width.toDouble() * page.height / page.width).roundToInt().coerceIn(1, MAXIMUM_SIDE)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap.asImageBitmap()
                    }
                }
            }
        } catch (exception: Exception) {
            null
        }
    }

    companion object {
        const val PIXELS_PER_MILLIMETRE = 4.0
        private const val MILLIMETRES_PER_POINT = 25.4 / 72.0
        private const val MAXIMUM_SIDE = 3000
    }
}
