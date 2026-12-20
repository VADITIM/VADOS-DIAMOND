package com.vaditim.notes.markdown

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.vaditim.notes.vault.ImageAlignment
import com.vaditim.notes.vault.ImageRow
import com.vaditim.notes.vault.InlineImage
import com.vaditim.notes.vault.MarkdownImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PictureSizing(val aspects: Map<String, Float> = emptyMap(), val widths: Map<String, Int> = emptyMap(), val available: Float = 0f)

data class PictureFrame(val image: InlineImage, val key: String, val width: Float, val height: Float)

data class PictureLine(val row: ImageRow, val frames: List<PictureFrame>, val height: Float)

class EncodedPicture(val mime: String, val base64: String, val width: Int, val height: Int)

object Pictures {
    const val GAP = 8f
    const val DEFAULT_WIDTH = 240
    const val MINIMUM_WIDTH = 48
    private const val DEFAULT_ASPECT = 4f / 3f
    private const val LONGEST_EDGE = 1280
    private const val DISPLAY_EDGE = 1080
    private const val QUALITY = 82
    private const val CACHE_BYTES = 48 * 1024 * 1024

    private val decoded = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun collapses(images: List<InlineImage>, lines: List<PictureLine>, fontScale: Float): List<Collapse> {
        if (images.isEmpty()) return emptyList()
        val rows = lines.associateBy { it.row.images.first().start }
        val inRows = lines.flatMap { line -> line.row.images.map { it.start } }.toSet()
        return images.mapNotNull { image ->
            val line = rows[image.start]
            when {
                line != null -> Collapse(line.row.lineStart, line.row.lineEnd, (line.height + GAP * 2) / fontScale)
                image.start in inRows -> null
                else -> Collapse(image.start, image.end, null)
            }
        }
    }

    fun lines(text: String, images: List<InlineImage>, sizing: PictureSizing): List<PictureLine> {
        if (images.isEmpty() || sizing.available <= 0f) return emptyList()
        return MarkdownImages.rows(text, images).map { row ->
            val keys = row.images.map { it.key(text) }
            val asked = row.images.mapIndexed { index, image -> (sizing.widths[keys[index]] ?: image.width ?: DEFAULT_WIDTH).toFloat().coerceAtLeast(MINIMUM_WIDTH.toFloat()) }
            val gaps = GAP * (row.images.size - 1)
            val total = asked.sum() + gaps
            val factor = if (total > sizing.available) ((sizing.available - gaps) / asked.sum()).coerceAtLeast(0.05f) else 1f
            val frames = row.images.mapIndexed { index, image ->
                val width = asked[index] * factor
                PictureFrame(image, keys[index], width, width / (sizing.aspects[keys[index]] ?: DEFAULT_ASPECT))
            }
            PictureLine(row, frames, frames.maxOf { it.height })
        }
    }

    fun collapsed(images: List<InlineImage>, original: Int): Int {
        var shift = 0
        for (image in images) {
            when {
                original >= image.end -> shift += image.end - image.start - 1
                original > image.start -> return image.start - shift + 1
                else -> break
            }
        }
        return original - shift
    }

    fun cached(key: String): ImageBitmap? = decoded.get(key)

    suspend fun decode(key: String, data: String): ImageBitmap? = decoded.get(key) ?: withContext(Dispatchers.Default) {
        try {
            val bytes = Base64.decode(data, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= DISPLAY_EDGE) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }) ?: return@withContext null
            bitmap.asImageBitmap().also { decoded.put(key, it) }
        } catch (exception: Exception) {
            null
        } catch (error: OutOfMemoryError) {
            decoded.evictAll()
            null
        }
    }

    suspend fun encode(context: Context, uri: Uri): EncodedPicture? = withContext(Dispatchers.IO) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > LONGEST_EDGE) {
                    val factor = LONGEST_EDGE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * factor).roundToInt(), (info.size.height * factor).roundToInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val isClear = bitmap.hasAlpha()
            val output = ByteArrayOutputStream()
            bitmap.compress(if (isClear) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG, QUALITY, output)
            EncodedPicture(if (isClear) "webp" else "jpeg", Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP), bitmap.width, bitmap.height)
        } catch (exception: Exception) {
            null
        }
    }

    fun insert(value: TextFieldValue, picture: EncodedPicture, density: Float, sizing: PictureSizing): TextFieldValue {
        val text = value.text
        val width = (picture.width / density).coerceAtMost(sizing.available).roundToInt().coerceAtLeast(MINIMUM_WIDTH)
        val token = MarkdownImages.token("", ImageAlignment.CENTER, width, picture.mime, picture.base64)
        val caret = value.selection.max
        val row = lines(text, MarkdownImages.find(text), sizing).firstOrNull { caret in it.row.lineStart..it.row.lineEnd }
        val (at, piece) = when {
            row != null && row.frames.sumOf { it.width.toDouble() } + width + GAP * row.frames.size <= sizing.available -> row.row.lineEnd to " $token"
            row != null -> row.row.lineEnd to "\n$token"
            else -> {
                val lineStart = text.lastIndexOf('\n', caret - 1).let { if (it < 0) 0 else it + 1 }
                val lineEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
                if (text.substring(lineStart, lineEnd).isBlank()) lineStart to token else lineEnd to "\n$token"
            }
        }
        val after = if (at < text.length && text[at] == '\n') "" else "\n"
        val inserted = text.substring(0, at) + piece + after + text.substring(at)
        return TextFieldValue(inserted, TextRange(at + piece.length + after.length))
    }

    fun move(text: String, image: InlineImage, target: Int): String? {
        val token = text.substring(image.start, image.end)
        val rows = MarkdownImages.rows(text)
        val own = rows.firstOrNull { row -> row.images.any { it.start == image.start } }
        val removal = when {
            own != null && own.images.size == 1 -> own.lineStart until (if (own.lineEnd < text.length) own.lineEnd + 1 else own.lineEnd)
            image.start > 0 && text[image.start - 1] == ' ' -> (image.start - 1) until image.end
            else -> image.start until image.end
        }
        val lineStart = text.lastIndexOf('\n', (target - 1).coerceAtLeast(-1)).let { if (target == 0 || it < 0) 0 else it + 1 }.coerceIn(0, text.length)
        val targetRow = rows.firstOrNull { lineStart in it.lineStart..it.lineEnd }
        if (targetRow != null && targetRow === own) return null
        val (at, piece) = if (targetRow != null) targetRow.lineEnd to " $token" else lineStart to "$token\n"
        if (at in removal) return null
        return if (at > removal.last) {
            val inserted = text.substring(0, at) + piece + text.substring(at)
            inserted.removeRange(removal.first, removal.last + 1)
        } else {
            val removed = text.removeRange(removal.first, removal.last + 1)
            removed.substring(0, at) + piece + removed.substring(at)
        }
    }

    fun export(context: Context, data: String, mime: String, name: String): Boolean = try {
        val bytes = Base64.decode(data, Base64.DEFAULT)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name + "." + mime.replace("jpeg", "jpg"))
            put(MediaStore.Images.Media.MIME_TYPE, "image/$mime")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Diamond")
        }
        val resolver = context.contentResolver
        val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (target == null) false else {
            resolver.openOutputStream(target)?.use { it.write(bytes) }
            true
        }
    } catch (exception: Exception) {
        false
    }
}
