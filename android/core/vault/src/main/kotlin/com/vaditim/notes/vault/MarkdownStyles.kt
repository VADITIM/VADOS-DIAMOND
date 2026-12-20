package com.vaditim.notes.vault

enum class MarkdownStyle {
    HEADING_ONE,
    HEADING_TWO,
    HEADING_THREE,
    HEADING_SMALL,
    BOLD,
    ITALIC,
    STRIKETHROUGH,
    UNDERLINE,
    INLINE_CODE,
    CODE_BLOCK,
    CODE_LANGUAGE,
    CODE_KEYWORD,
    CODE_TYPE,
    CODE_STRING,
    CODE_NUMBER,
    CODE_COMMENT,
    CODE_CALL,
    QUOTE,
    LIST_MARKER,
    TASK_DONE,
    LINK,
    WIKI_LINK,
    SYNTAX,
}

data class MarkdownSpan(val start: Int, val end: Int, val style: MarkdownStyle)

object MarkdownStyles {
    private val headingPattern = Regex("^(#{1,6})[ \\t]+")
    private val listPattern = Regex("^([ \\t]*)([-*+]|\\d{1,9}[.)])[ \\t]+(\\[[ xX]\\][ \\t]+)?")
    private val quotePattern = Regex("^[ \\t]*>[ \\t]?")
    private val fencePattern = Regex("^[ \\t]*(```|~~~)[ \\t]*([^`\\s]*)")
    private val inlinePatterns = listOf(
        Regex("`([^`\\n]+)`") to MarkdownStyle.INLINE_CODE,
        Regex("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*") to MarkdownStyle.BOLD,
        Regex("__(?=\\S)(.+?)(?<=\\S)__") to MarkdownStyle.BOLD,
        Regex("(?<![*\\w])\\*(?=[^*\\s])([^*\\n]+?)(?<=\\S)\\*(?![*\\w])") to MarkdownStyle.ITALIC,
        Regex("(?<![_\\w])_(?=[^_\\s])([^_\\n]+?)(?<=\\S)_(?![_\\w])") to MarkdownStyle.ITALIC,
        Regex("~~(?=\\S)(.+?)(?<=\\S)~~") to MarkdownStyle.STRIKETHROUGH,
        Regex("<u>(.+?)</u>") to MarkdownStyle.UNDERLINE,
        Regex("\\[\\[([^\\]\\n]+)\\]\\]") to MarkdownStyle.WIKI_LINK,
        Regex("\\[([^\\]\\n]+)\\]\\(([^)\\n]+)\\)") to MarkdownStyle.LINK,
    )

    fun spans(text: String): List<MarkdownSpan> {
        val spans = mutableListOf<MarkdownSpan>()
        var lineStart = 0
        var fenceStart = -1
        var language: CodeLanguage? = null
        var isInsideComment = false
        while (lineStart <= text.length) {
            val newline = text.indexOf('\n', lineStart)
            val lineEnd = if (newline < 0) text.length else newline
            val line = text.substring(lineStart, lineEnd)
            val fence = fencePattern.find(line)
            when {
                fenceStart >= 0 && fence != null && fence.groupValues[2].isEmpty() -> {
                    spans += MarkdownSpan(fenceStart, lineEnd, MarkdownStyle.CODE_BLOCK)
                    spans += MarkdownSpan(lineStart, lineEnd, MarkdownStyle.SYNTAX)
                    fenceStart = -1
                }
                fenceStart >= 0 -> language?.let { isInsideComment = CodeLanguages.spans(it, line, lineStart, isInsideComment, spans) }
                fence != null -> {
                    fenceStart = lineStart
                    language = CodeLanguages.of(fence.groupValues[2])
                    isInsideComment = false
                    val info = fence.groups[2]!!.range
                    spans += MarkdownSpan(lineStart, lineStart + info.first, MarkdownStyle.SYNTAX)
                    if (!info.isEmpty()) spans += MarkdownSpan(lineStart + info.first, lineStart + info.last + 1, MarkdownStyle.CODE_LANGUAGE)
                }
                else -> lineSpans(line, lineStart, spans)
            }
            if (newline < 0) break
            lineStart = newline + 1
        }
        if (fenceStart >= 0) spans += MarkdownSpan(fenceStart, text.length, MarkdownStyle.CODE_BLOCK)
        return spans
    }

    fun frontMatterEnd(text: String): Int {
        if (!text.startsWith("---\n") && !text.startsWith("---\r\n")) return 0
        val close = Regex("^---[ \\t]*$", RegexOption.MULTILINE).find(text, 4) ?: return 0
        return minOf(text.length, close.range.last + 2)
    }

    private fun lineSpans(line: String, offset: Int, spans: MutableList<MarkdownSpan>) {
        var contentStart = 0
        headingPattern.find(line)?.let { match ->
            val style = when (match.groupValues[1].length) {
                1 -> MarkdownStyle.HEADING_ONE
                2 -> MarkdownStyle.HEADING_TWO
                3 -> MarkdownStyle.HEADING_THREE
                else -> MarkdownStyle.HEADING_SMALL
            }
            spans += MarkdownSpan(offset, offset + line.length, style)
            spans += MarkdownSpan(offset, offset + match.range.last + 1, MarkdownStyle.SYNTAX)
            contentStart = match.range.last + 1
        }
        quotePattern.find(line)?.takeIf { contentStart == 0 }?.let { match ->
            spans += MarkdownSpan(offset, offset + line.length, MarkdownStyle.QUOTE)
            spans += MarkdownSpan(offset, offset + match.range.last + 1, MarkdownStyle.SYNTAX)
            contentStart = match.range.last + 1
        }
        listPattern.find(line)?.takeIf { contentStart == 0 }?.let { match ->
            val markerStart = match.groups[2]!!.range.first
            spans += MarkdownSpan(offset + markerStart, offset + match.groups[2]!!.range.last + 1, MarkdownStyle.LIST_MARKER)
            val task = match.groups[3]
            if (task != null && task.value.contains('x', ignoreCase = true)) {
                spans += MarkdownSpan(offset + match.range.last + 1, offset + line.length, MarkdownStyle.TASK_DONE)
            }
            contentStart = match.range.last + 1
        }
        val claimed = BooleanArray(line.length)
        for ((pattern, style) in inlinePatterns) {
            for (match in pattern.findAll(line, contentStart)) {
                val range = match.range
                if ((range.first..range.last).any { claimed[it] }) continue
                val inner = match.groups[1]!!.range
                spans += MarkdownSpan(offset + range.first, offset + range.last + 1, style)
                spans += MarkdownSpan(offset + range.first, offset + inner.first, MarkdownStyle.SYNTAX)
                spans += MarkdownSpan(offset + inner.last + 1, offset + range.last + 1, MarkdownStyle.SYNTAX)
                if (style == MarkdownStyle.INLINE_CODE) for (index in range) claimed[index] = true
            }
        }
    }
}
