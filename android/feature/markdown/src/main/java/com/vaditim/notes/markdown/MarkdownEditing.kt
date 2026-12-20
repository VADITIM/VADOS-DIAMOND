package com.vaditim.notes.markdown

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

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
        val match = LIST_PREFIX.find(line) ?: return next
        val marker = match.value
        if (line.length == marker.length) {
            val cleared = next.text.substring(0, lineStart) + next.text.substring(caret)
            return TextFieldValue(cleared, TextRange(lineStart))
        }
        val following = match.groups[2]?.value?.toIntOrNull()?.let { number -> marker.replaceFirst(number.toString(), (number + 1).toString()) } ?: marker
        val continued = following.replace("[x]", "[ ]").replace("[X]", "[ ]")
        val inserted = next.text.substring(0, caret) + continued + next.text.substring(caret)
        return TextFieldValue(inserted, TextRange(caret + continued.length))
    }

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

    private fun shift(selection: TextRange, delta: Int, from: Int): TextRange =
        TextRange(if (selection.start >= from) (selection.start + delta).coerceAtLeast(from) else selection.start, if (selection.end >= from) (selection.end + delta).coerceAtLeast(from) else selection.end)

    private val FENCE = Regex("^([ \\t]*)(```|~~~)")
    private val LIST_PREFIX = Regex("^([ \\t]*)(?:[-*+]|(\\d{1,9})[.)])[ \\t]+(?:\\[[ xX]\\][ \\t]+)?")
}
