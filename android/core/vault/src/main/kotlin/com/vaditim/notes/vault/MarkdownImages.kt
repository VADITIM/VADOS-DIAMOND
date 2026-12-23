package com.vaditim.notes.vault

enum class ImageAlignment(val word: String) {
    START("start"),
    CENTER("center"),
    END("end");

    companion object {
        fun of(word: String): ImageAlignment? = when (word.trim().lowercase()) {
            "start", "left" -> START
            "center", "centre", "middle" -> CENTER
            "end", "right" -> END
            else -> null
        }
    }
}

data class InlineImage(
    val start: Int,
    val end: Int,
    val label: String,
    val alignment: ImageAlignment,
    val width: Int?,
    val mime: String,
    val altStart: Int,
    val altEnd: Int,
    val dataStart: Int,
    val dataEnd: Int,
) {
    fun key(text: String): String {
        val length = dataEnd - dataStart
        val sample = KEY_SAMPLE.coerceAtMost(length)
        return length.toString() + ":" + text.substring(dataStart, dataStart + sample) + text.substring(dataEnd - sample, dataEnd)
    }

    fun data(text: String): String = text.substring(dataStart, dataEnd)

    private companion object {
        const val KEY_SAMPLE = 48
    }
}

data class ImageRow(val lineStart: Int, val lineEnd: Int, val images: List<InlineImage>) {
    val alignment: ImageAlignment get() = images.first().alignment
}

data class ImageRepair(val text: String, val cursor: Int)

object MarkdownImages {
    private val pattern = Regex("""!\[([^\]\n]*)]\((data:image/([A-Za-z0-9.+-]+);base64,([A-Za-z0-9+/=]*))\)""")

    fun find(text: String): List<InlineImage> {
        if (!text.contains("](data:image/")) return emptyList()
        return pattern.findAll(text).map { match ->
            val alt = match.groups[1]!!
            val data = match.groups[4]!!
            val parts = alt.value.split('|')
            val alignment = parts.firstNotNullOfOrNull { ImageAlignment.of(it) } ?: ImageAlignment.START
            val width = parts.lastOrNull()?.trim()?.toIntOrNull()?.takeIf { it > 0 }
            val label = parts.filter { ImageAlignment.of(it) == null && it.trim().toIntOrNull() == null }.joinToString("|").trim()
            InlineImage(
                start = match.range.first,
                end = match.range.last + 1,
                label = label,
                alignment = alignment,
                width = width,
                mime = match.groups[3]!!.value,
                altStart = alt.range.first,
                altEnd = alt.range.last + 1,
                dataStart = data.range.first,
                dataEnd = data.range.last + 1,
            )
        }.toList()
    }

    fun alt(label: String, alignment: ImageAlignment, width: Int?): String =
        listOfNotNull(label.trim().ifEmpty { null }, alignment.word, width?.toString()).joinToString("|")

    fun token(label: String, alignment: ImageAlignment, width: Int?, mime: String, base64: String): String =
        "![" + alt(label, alignment, width) + "](data:image/" + mime + ";base64," + base64 + ")"

    fun rewrite(text: String, image: InlineImage, alignment: ImageAlignment = image.alignment, width: Int? = image.width): String =
        text.replaceRange(image.altStart, image.altEnd, alt(image.label, alignment, width))

    fun rows(text: String, images: List<InlineImage> = find(text)): List<ImageRow> {
        if (images.isEmpty()) return emptyList()
        val rows = mutableListOf<ImageRow>()
        var index = 0
        while (index < images.size) {
            val first = images[index]
            val lineStart = text.lastIndexOf('\n', first.start - 1).let { if (it < 0) 0 else it + 1 }
            val lineEnd = text.indexOf('\n', first.end).let { if (it < 0) text.length else it }
            val onLine = mutableListOf<InlineImage>()
            while (index < images.size && images[index].start < lineEnd) {
                onLine += images[index]
                index++
            }
            var cursor = lineStart
            var isPictureLine = true
            for (image in onLine) {
                if (text.substring(cursor, image.start).isNotBlank()) isPictureLine = false
                cursor = image.end
            }
            if (text.substring(cursor, lineEnd).isNotBlank()) isPictureLine = false
            if (isPictureLine) rows += ImageRow(lineStart, lineEnd, onLine)
        }
        return rows
    }

    fun move(text: String, image: InlineImage, target: Int, isBelow: Boolean, images: List<InlineImage> = find(text)): String {
        val row = rows(text, images).firstOrNull { image in it.images }
        val isAlone = row != null && row.images.size == 1
        val targetStart = text.lastIndexOf('\n', (target - 1).coerceAtLeast(0)).let { if (target <= 0 || it < 0) 0 else it + 1 }
        val targetEnd = text.indexOf('\n', target.coerceIn(0, text.length)).let { if (it < 0) text.length else it }
        val ownStart = row?.lineStart ?: text.lastIndexOf('\n', image.start - 1).let { if (it < 0) 0 else it + 1 }
        if (targetStart == ownStart) return text
        val token = text.substring(image.start, image.end)
        val removeStart = if (isAlone) row!!.lineStart else image.start
        var removeEnd = if (isAlone) (row!!.lineEnd + 1).coerceAtMost(text.length) else image.end
        if (!isAlone && removeEnd < text.length && text[removeEnd] == ' ') removeEnd++
        val removed = text.removeRange(removeStart, removeEnd)
        val shift = removeEnd - removeStart
        return if (isBelow) {
            val at = if (targetEnd >= removeEnd) targetEnd - shift else targetEnd
            removed.substring(0, at) + "\n" + token + removed.substring(at)
        } else {
            val at = if (targetStart >= removeEnd) targetStart - shift else targetStart
            removed.substring(0, at) + token + "\n" + removed.substring(at)
        }
    }

    fun protect(old: String, new: String, images: List<InlineImage> = find(old)): ImageRepair? {
        if (images.isEmpty() || old == new) return null
        val shorter = minOf(old.length, new.length)
        var prefix = 0
        while (prefix < shorter && old[prefix] == new[prefix]) prefix++
        var suffix = 0
        while (suffix < shorter - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
        val changeStart = prefix
        val changeEnd = old.length - suffix
        val inserted = new.substring(prefix, new.length - suffix)
        val damaged = images.filter { image ->
            if (changeStart == changeEnd) changeStart > image.start && changeStart < image.end
            else changeStart < image.end && changeEnd > image.start
        }
        if (damaged.isEmpty()) return null
        if (changeStart == changeEnd) {
            val image = damaged.first()
            return ImageRepair(old.substring(0, image.end) + inserted + old.substring(image.end), image.end + inserted.length)
        }
        val removeStart = minOf(changeStart, damaged.minOf { it.start })
        val removeEnd = maxOf(changeEnd, damaged.maxOf { it.end })
        return ImageRepair(old.substring(0, removeStart) + inserted + old.substring(removeEnd), removeStart + inserted.length)
    }
}
