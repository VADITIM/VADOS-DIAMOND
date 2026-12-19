package com.vaditim.notes.explorer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream

internal object IconImage {
    fun shrink(context: Context, picked: Uri): ByteArray? = runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, picked)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, information, _ ->
            val shorter = minOf(information.size.width, information.size.height).coerceAtLeast(1)
            val scale = (ICON_EDGE.toFloat() / shorter).coerceAtMost(1f)
            decoder.setTargetSize((information.size.width * scale).toInt().coerceAtLeast(1), (information.size.height * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val edge = minOf(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, (decoded.width - edge) / 2, (decoded.height - edge) / 2, edge, edge)
        ByteArrayOutputStream().use { stream ->
            square.compress(Bitmap.CompressFormat.PNG, FULL_QUALITY, stream)
            stream.toByteArray()
        }
    }.getOrNull()

    private const val ICON_EDGE = 256
    private const val FULL_QUALITY = 100
}
