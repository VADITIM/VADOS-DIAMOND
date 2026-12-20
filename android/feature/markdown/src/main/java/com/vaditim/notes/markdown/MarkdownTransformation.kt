package com.vaditim.notes.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Palette
import com.vaditim.notes.vault.MarkdownStyle
import com.vaditim.notes.vault.MarkdownStyles

data class Collapse(val start: Int, val end: Int, val height: Float?)

class CollapseMapping(private val collapses: List<Collapse>) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        var shift = 0
        for (collapse in collapses) {
            when {
                offset >= collapse.end -> shift += collapse.end - collapse.start - 1
                offset > collapse.start -> return collapse.start - shift + 1
                else -> break
            }
        }
        return offset - shift
    }

    override fun transformedToOriginal(offset: Int): Int {
        var shift = 0
        for (collapse in collapses) {
            if (offset <= collapse.start - shift) break
            shift += collapse.end - collapse.start - 1
        }
        return offset + shift
    }
}

class MarkdownTransformation(
    private val accent: Color,
    private val isStyled: Boolean,
    private val isRendered: Boolean = false,
    private val editing: IntRange = IntRange.EMPTY,
    private val collapses: List<Collapse> = emptyList(),
) : VisualTransformation {
    private var cachedText: String? = null
    private var cachedResult: AnnotatedString? = null
    private val mapping = CollapseMapping(collapses)

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = if (raw == cachedText) cachedResult!! else style(raw).also {
            cachedText = raw
            cachedResult = it
        }
        return TransformedText(styled, if (collapses.isEmpty()) OffsetMapping.Identity else mapping)
    }

    override fun equals(other: Any?): Boolean = other is MarkdownTransformation && other.accent == accent && other.isStyled == isStyled &&
        other.isRendered == isRendered && other.editing == editing && other.collapses == collapses

    override fun hashCode(): Int = (((accent.hashCode() * 31 + isStyled.hashCode()) * 31 + isRendered.hashCode()) * 31 + editing.hashCode()) * 31 + collapses.hashCode()

    private fun shownEditing(): IntRange =
        if (editing.isEmpty()) editing else mapping.originalToTransformed(editing.first)..mapping.originalToTransformed(editing.last)

    private fun isHidden(start: Int, end: Int, shownEditing: IntRange): Boolean =
        isRendered && (shownEditing.isEmpty() || end < shownEditing.first || start > shownEditing.last)

    private fun collapsed(raw: String): String {
        if (collapses.isEmpty()) return raw
        val builder = StringBuilder(raw.length.coerceAtMost(SHOWN_CAPACITY))
        var cursor = 0
        for (collapse in collapses) {
            builder.append(raw, cursor, collapse.start)
            builder.append(if (collapse.height != null) PICTURE else INLINE_PICTURE)
            cursor = collapse.end
        }
        builder.append(raw, cursor, raw.length)
        return builder.toString()
    }

    private fun style(raw: String): AnnotatedString {
        val shown = collapsed(raw)
        val builder = AnnotatedString.Builder(shown)
        var shift = 0
        for (collapse in collapses) {
            val at = collapse.start - shift
            shift += collapse.end - collapse.start - 1
            if (collapse.height == null) {
                builder.addStyle(SpanStyle(color = Palette.codeTint, background = Palette.sunken), at, at + 1)
            } else {
                builder.addStyle(SpanStyle(color = Color.Transparent), at, at + 1)
                builder.addStyle(ParagraphStyle(lineHeight = collapse.height.sp, lineHeightStyle = PICTURE_LINE), at, at + 1)
            }
        }
        if (!isStyled && !isRendered) return builder.toAnnotatedString()
        val shownEditing = shownEditing()
        val frontMatter = MarkdownStyles.frontMatterEnd(shown)
        if (frontMatter > 0) builder.addStyle(SpanStyle(color = Palette.textFaint, fontFamily = Faces.code), 0, frontMatter)
        val hidden = mutableListOf<IntRange>()
        for (span in MarkdownStyles.spans(shown)) {
            if (span.end <= frontMatter || span.start >= span.end) continue
            val start = span.start.coerceAtLeast(frontMatter)
            val end = span.end.coerceAtMost(shown.length)
            if (span.style == MarkdownStyle.SYNTAX && isHidden(start, end, shownEditing)) hidden += start until end
            else builder.addStyle(styleOf(span.style), start, end)
        }
        hidden.forEach { range -> builder.addStyle(HIDDEN, range.first, range.last + 1) }
        return builder.toAnnotatedString()
    }

    private fun styleOf(style: MarkdownStyle): SpanStyle = when (style) {
        MarkdownStyle.HEADING_ONE -> SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Palette.textBright, fontFamily = Faces.sans)
        MarkdownStyle.HEADING_TWO -> SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.textBright, fontFamily = Faces.sans)
        MarkdownStyle.HEADING_THREE -> SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.textBright, fontFamily = Faces.sans)
        MarkdownStyle.HEADING_SMALL -> SpanStyle(fontWeight = FontWeight.Bold, color = Palette.textBright)
        MarkdownStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold, color = Palette.textBright)
        MarkdownStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic, fontFamily = Faces.sans)
        MarkdownStyle.STRIKETHROUGH -> SpanStyle(textDecoration = TextDecoration.LineThrough, color = Palette.textMuted)
        MarkdownStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
        MarkdownStyle.INLINE_CODE -> SpanStyle(fontFamily = Faces.code, color = Palette.codeTint, background = Palette.sunken)
        MarkdownStyle.CODE_BLOCK -> SpanStyle(fontFamily = Faces.code, color = Palette.textBody, background = Palette.sunkenDeep)
        MarkdownStyle.CODE_LANGUAGE -> SpanStyle(fontFamily = Faces.code, color = accent, fontWeight = FontWeight.Bold)
        MarkdownStyle.CODE_KEYWORD -> SpanStyle(color = Palette.codeTint, fontWeight = FontWeight.Bold)
        MarkdownStyle.CODE_TYPE -> SpanStyle(color = Palette.navigation)
        MarkdownStyle.CODE_STRING -> SpanStyle(color = Palette.create)
        MarkdownStyle.CODE_NUMBER -> SpanStyle(color = Palette.edit)
        MarkdownStyle.CODE_COMMENT -> SpanStyle(color = Palette.textFaint, fontStyle = FontStyle.Italic)
        MarkdownStyle.CODE_CALL -> SpanStyle(color = Palette.view)
        MarkdownStyle.QUOTE -> SpanStyle(color = Palette.textMuted, fontStyle = FontStyle.Italic)
        MarkdownStyle.LIST_MARKER -> SpanStyle(color = accent, fontWeight = FontWeight.Bold)
        MarkdownStyle.TASK_DONE -> SpanStyle(color = Palette.textFaint, textDecoration = TextDecoration.LineThrough)
        MarkdownStyle.LINK, MarkdownStyle.WIKI_LINK -> SpanStyle(color = Palette.navigation)
        MarkdownStyle.SYNTAX -> SpanStyle(color = Palette.textFaint)
    }

    private companion object {
        val HIDDEN = SpanStyle(color = Color.Transparent, fontSize = 0.01.sp, letterSpacing = 0.sp)
        val PICTURE_LINE = LineHeightStyle(LineHeightStyle.Alignment.Bottom, LineHeightStyle.Trim.None)
        const val PICTURE = '\uFFFC'
        const val INLINE_PICTURE = '\u25A3'
        const val SHOWN_CAPACITY = 1 shl 16
    }
}
