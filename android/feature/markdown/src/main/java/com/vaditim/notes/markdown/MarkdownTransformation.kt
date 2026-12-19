package com.vaditim.notes.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Palette
import com.vaditim.notes.vault.MarkdownStyle
import com.vaditim.notes.vault.MarkdownStyles

class MarkdownTransformation(private val accent: Color, private val isRendered: Boolean = false, private val editing: IntRange = IntRange.EMPTY) : VisualTransformation {
    private var cachedText: String? = null
    private var cachedResult: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = if (raw == cachedText) cachedResult!! else style(raw).also {
            cachedText = raw
            cachedResult = it
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean = other is MarkdownTransformation && other.accent == accent && other.isRendered == isRendered && other.editing == editing

    override fun hashCode(): Int = (accent.hashCode() * 31 + isRendered.hashCode()) * 31 + editing.hashCode()

    private fun isHidden(start: Int, end: Int): Boolean = isRendered && (editing.isEmpty() || end < editing.first || start > editing.last)

    private fun style(raw: String): AnnotatedString {
        val builder = AnnotatedString.Builder(raw)
        val frontMatter = MarkdownStyles.frontMatterEnd(raw)
        if (frontMatter > 0) builder.addStyle(SpanStyle(color = Palette.textFaint, fontFamily = Faces.code), 0, frontMatter)
        val hidden = mutableListOf<IntRange>()
        for (span in MarkdownStyles.spans(raw)) {
            if (span.end <= frontMatter || span.start >= span.end) continue
            val start = span.start.coerceAtLeast(frontMatter)
            val end = span.end.coerceAtMost(raw.length)
            if (span.style == MarkdownStyle.SYNTAX && isHidden(start, end)) hidden += start until end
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
        MarkdownStyle.QUOTE -> SpanStyle(color = Palette.textMuted, fontStyle = FontStyle.Italic)
        MarkdownStyle.LIST_MARKER -> SpanStyle(color = accent, fontWeight = FontWeight.Bold)
        MarkdownStyle.TASK_DONE -> SpanStyle(color = Palette.textFaint, textDecoration = TextDecoration.LineThrough)
        MarkdownStyle.LINK, MarkdownStyle.WIKI_LINK -> SpanStyle(color = Palette.navigation)
        MarkdownStyle.SYNTAX -> SpanStyle(color = Palette.textFaint)
    }

    private companion object {
        val HIDDEN = SpanStyle(color = Color.Transparent, fontSize = 0.01.sp, letterSpacing = 0.sp)
    }
}
