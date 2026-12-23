package com.vaditim.notes.markdown

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.vaditim.notes.vault.ListOutline

object MarkdownEditing {
    fun wrap(value: TextFieldValue, marker: String, closing: String = marker): TextFieldValue {
        val start = value.selection.min
        val end = value.selection.max
        val text = value.text
        val selected = text.substring(start, end)
        val isWrapped = start >= marker.length && end + closing.length <= text.length &&
            text.substring(start - marker.length, start) == marker && text.substring(end, end + closing.length) == closing
        if (isWrapped) {
            val unwrapped = text.substring(0, start - marker.length) + selected + text.substring(end + closing.length)
            return TextFieldValue(unwrapped, TextRange(start - marker.length, end - marker.length))
        }
        val wrapped = text.substring(0, start) + marker + selected + closing + text.substring(end)
        return TextFieldValue(wrapped, TextRange(start + marker.length, end + marker.length))
    }

    fun toggleLinePrefix(value: TextFieldValue, prefix: String, alternatives: List<String> = emptyList()): TextFieldValue {
        val text = value.text
        val lineStart = text.lastIndexOf('\n', (value.selection.min - 1).coerceAtLeast(-1)).let { if (it < 0) 0 else it + 1 }.coerceAtMost(value.selection.min)
        val existing = (listOf(prefix) + alternatives).sortedByDescending { it.length }.firstOrNull { text.startsWith(it, lineStart) }
        return if (existing == prefix) {
            TextFieldValue(text.removeRange(lineStart, lineStart + prefix.length), shift(value.selection, -prefix.length, lineStart))
        } else {
            val removed = existing?.length ?: 0
            val replaced = text.substring(0, lineStart) + prefix + text.substring(lineStart + removed)
            TextFieldValue(replaced, shift(value.selection, prefix.length - removed, lineStart))
        }
    }

    fun continueList(previous: TextFieldValue, next: TextFieldValue): TextFieldValue {
        val isSingleNewline = next.text.length == previous.text.length + 1 && next.selection.collapsed &&
            next.selection.start > 0 && next.text[next.selection.start - 1] == '\n' && previous.selection.collapsed
        if (!isSingleNewline) return next
        val caret = next.selection.start
        val lineStart = next.text.lastIndexOf('\n', caret - 2).let { if (it < 0) 0 else it + 1 }
        val line = next.text.substring(lineStart, caret - 1)
        val match = ListOutline.PREFIX.find(line) ?: return next
        val marker = match.value
        if (line.length == marker.length) {
            val indentation = match.groups[1]!!.value
            if (indentation.isNotEmpty()) {
                val removed = unindentWidth(indentation)
                val shifted = next.text.substring(0, lineStart) + next.text.substring(lineStart + removed, caret - 1) + next.text.substring(caret)
                return renumbered(TextFieldValue(shifted, TextRange(caret - 1 - removed)), lineStart)
            }
            val cleared = next.text.substring(0, lineStart) + next.text.substring(caret)
            return TextFieldValue(cleared, TextRange(lineStart))
        }
        val following = match.groups[3]?.value?.toIntOrNull()?.let { number -> marker.replaceFirst(number.toString(), (number + 1).toString()) } ?: marker
        val continued = following.replace("[x]", "[ ]").replace("[X]", "[ ]")
        val inserted = next.text.substring(0, caret) + continued + next.text.substring(caret)
        return TextFieldValue(inserted, TextRange(caret + continued.length))
    }

    fun deepenList(previous: TextFieldValue, next: TextFieldValue): TextFieldValue {
        val caret = next.selection.start
        val isSingleSpace = next.text.length == previous.text.length + 1 && next.selection.collapsed && previous.selection.collapsed &&
            caret > 0 && previous.selection.start == caret - 1 && next.text[caret - 1] == ' '
        if (!isSingleSpace) return next
        val lineStart = lineStartAt(next.text, caret - 1)
        val lineEnd = previous.text.indexOf('\n', lineStart).let { if (it < 0) previous.text.length else it }
        val prefix = ListOutline.PREFIX.find(previous.text.substring(lineStart, lineEnd))?.value ?: return next
        if (lineStart + prefix.length != caret - 1) return next
        return indent(previous, isDeeper = true)
    }

    private fun renumbered(value: TextFieldValue, lineStart: Int): TextFieldValue {
        val text = value.text
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val number = ListOutline.PREFIX.find(text.substring(lineStart, lineEnd))?.groups?.get(3) ?: return value
        val next = ListOutline.numberAt(text, lineStart).toString()
        if (next == number.value) return value
        val from = lineStart + number.range.first
        val replaced = text.replaceRange(from, from + number.value.length, next)
        return TextFieldValue(replaced, shift(value.selection, next.length - number.value.length, from))
    }

    private fun lineStartAt(text: String, offset: Int): Int = if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1

    fun cycleHeading(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val lineStart = text.lastIndexOf('\n', (value.selection.min - 1).coerceAtLeast(-1)).let { if (it < 0) 0 else it + 1 }.coerceAtMost(value.selection.min)
        val next = when {
            text.startsWith("### ", lineStart) -> ""
            text.startsWith("## ", lineStart) -> "### "
            text.startsWith("# ", lineStart) -> "## "
            else -> "# "
        }
        if (next.isEmpty()) return toggleLinePrefix(value, "### ")
        return toggleLinePrefix(value, next, listOf("### ", "## ", "# ").filter { it != next })
    }

    fun codeBlock(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min
        val end = value.selection.max
        val before = if (start == 0 || text[start - 1] == '\n') "" else "\n"
        val after = if (end == text.length || text[end] == '\n') "" else "\n"
        val opening = before + "```\n"
        val inserted = text.substring(0, start) + opening + text.substring(start, end) + "\n```" + after + text.substring(end)
        return TextFieldValue(inserted, TextRange(start + opening.length, end + opening.length))
    }

    fun closeFence(previous: TextFieldValue, next: TextFieldValue): TextFieldValue {
        val isSingleNewline = next.text.length == previous.text.length + 1 && next.selection.collapsed &&
            next.selection.start > 0 && next.text[next.selection.start - 1] == '\n' && previous.selection.collapsed
        if (!isSingleNewline) return next
        val caret = next.selection.start
        val lineStart = next.text.lastIndexOf('\n', caret - 2).let { if (it < 0) 0 else it + 1 }
        val line = next.text.substring(lineStart, caret - 1)
        val opening = FENCE.find(line) ?: return next
        val fencesBefore = next.text.substring(0, lineStart).lines().count { FENCE.containsMatchIn(it) }
        if (fencesBefore % 2 != 0) return next
        val fencesAfter = next.text.substring(caret).lines().count { FENCE.containsMatchIn(it) }
        if (fencesAfter % 2 != 0) return next
        val indent = opening.groupValues[1]
        val closing = "\n" + indent + opening.groupValues[2]
        val inserted = next.text.substring(0, caret) + indent + closing + next.text.substring(caret)
        return TextFieldValue(inserted, TextRange(caret + indent.length))
    }

    fun indent(value: TextFieldValue, isDeeper: Boolean): TextFieldValue {
        val text = value.text
        val first = text.lastIndexOf('\n', (value.selection.min - 1).coerceAtLeast(-1)).let { if (it < 0) 0 else it + 1 }.coerceAtMost(value.selection.min)
        val lineStarts = buildList {
            add(first)
            var cursor = text.indexOf('\n', first)
            while (cursor in 0 until value.selection.max) {
                add(cursor + 1)
                cursor = text.indexOf('\n', cursor + 1)
            }
        }
        val builder = StringBuilder(text)
        var start = value.selection.start
        var end = value.selection.end
        for (lineStart in lineStarts.reversed()) {
            val delta = if (isDeeper) {
                builder.insert(lineStart, INDENT_UNIT)
                INDENT_UNIT.length
            } else {
                val leading = builder.substring(lineStart).takeWhile { it == ' ' || it == '\t' }
                val removed = unindentWidth(leading)
                builder.delete(lineStart, lineStart + removed)
                -removed
            }
            if (start >= lineStart) start = (start + delta).coerceAtLeast(lineStart)
            if (end >= lineStart) end = (end + delta).coerceAtLeast(lineStart)
        }
        val shifted = TextFieldValue(builder.toString(), TextRange(start, end))
        return if (lineStarts.size == 1) renumbered(shifted, first) else shifted
    }

    private fun unindentWidth(leading: String): Int = when {
        leading.startsWith('\t') -> 1
        else -> leading.takeWhile { it == ' ' }.length.coerceAtMost(INDENT_UNIT.length)
    }

    private fun shift(selection: TextRange, delta: Int, from: Int): TextRange =
        TextRange(if (selection.start >= from) (selection.start + delta).coerceAtLeast(from) else selection.start, if (selection.end >= from) (selection.end + delta).coerceAtLeast(from) else selection.end)

    const val INDENT_UNIT = "    "

    private val FENCE = Regex("^([ \\t]*)(```|~~~)")
}
