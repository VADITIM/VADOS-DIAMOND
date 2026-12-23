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
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Palette
import com.vaditim.notes.vault.InlineImage
import com.vaditim.notes.vault.ListLine
import com.vaditim.notes.vault.ListOutline
import com.vaditim.notes.vault.MarkdownImages
import com.vaditim.notes.vault.MarkdownStyle
import com.vaditim.notes.vault.MarkdownStyles

data class MarkdownLook(
    val accent: Color,
    val isRendered: Boolean = false,
    val editing: IntRange = IntRange.EMPTY,
    val isBionic: Boolean = false,
    val sizing: PictureSizing = PictureSizing(),
    val fontScale: Float = 1f,
)

class MarkdownTransformation(private val look: MarkdownLook) : VisualTransformation {
    private var cachedText: String? = null
    private var cachedResult: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        cachedResult?.let { if (raw == cachedText) return it }
        return transform(raw).also {
            cachedText = raw
            cachedResult = it
        }
    }

    override fun equals(other: Any?): Boolean = other is MarkdownTransformation && other.look == look

    override fun hashCode(): Int = look.hashCode()

    private fun transform(raw: String): TransformedText {
        val images = MarkdownImages.find(raw)
        val collapsed = collapse(raw, images)
        val editing = if (look.editing.isEmpty()) look.editing else Pictures.collapsed(images, look.editing.first)..Pictures.collapsed(images, look.editing.last)
        val items = listItems(collapsed)
        val shown = if (items.isEmpty()) collapsed else breaksBeside(collapsed, items)
        val builder = AnnotatedString.Builder(shown)
        if (look.isBionic) bionic(builder, collapsed)
        style(builder, collapsed, editing)
        items.forEach { item ->
            val hanging = (item.columns * MONO_ADVANCE).em
            if (item.contentStart > item.start) builder.addStyle(if (item.isContinuation) HIDDEN else SpanStyle(fontFamily = Faces.code), item.start, item.contentStart)
            if (ListMarkers.isDrawn(item)) builder.addStyle(DRAWN_MARKER, item.markerStart, item.markerEnd)
            builder.addStyle(ParagraphStyle(textIndent = TextIndent(if (item.isContinuation) hanging else 0.sp, hanging), lineHeightStyle = LIST_LINE), item.start, (item.end + 1).coerceAtMost(collapsed.length))
        }
        if (images.isNotEmpty()) pictures(builder, raw, collapsed, images)
        val mapping = if (images.isEmpty()) OffsetMapping.Identity else ImageMapping(images)
        return TransformedText(builder.toAnnotatedString(), mapping)
    }

    private fun pictures(builder: AnnotatedString.Builder, raw: String, collapsed: String, images: List<InlineImage>) {
        val lines = Pictures.lines(raw, images, look.sizing)
        val inRows = lines.flatMap { line -> line.row.images.map { it.start } }.toSet()
        for (image in images) {
            val at = Pictures.collapsed(images, image.start)
            builder.addStyle(if (image.start in inRows) HIDDEN_PLACEHOLDER else SpanStyle(color = look.accent), at, at + 1)
        }
        for (line in lines) {
            val start = Pictures.collapsed(images, line.row.lineStart)
            val end = Pictures.collapsed(images, line.row.lineEnd).coerceAtMost(collapsed.length)
            if (end > start) builder.addStyle(ParagraphStyle(lineHeight = ((line.height + Pictures.GAP * 2) / look.fontScale).sp, lineHeightStyle = PICTURE_LINE), start, end)
        }
    }

    private fun breaksBeside(raw: String, items: List<ListLine>): String {
        val characters = raw.toCharArray()
        for (item in items) {
            if (item.start > 0 && characters[item.start - 1] == '\n') characters[item.start - 1] = PARAGRAPH_JOINT
            if (item.end < characters.size && characters[item.end] == '\n') characters[item.end] = PARAGRAPH_JOINT
        }
        return String(characters)
    }

    private fun isHidden(start: Int, end: Int, editing: IntRange): Boolean = look.isRendered && (editing.isEmpty() || end < editing.first || start > editing.last)

    private fun style(builder: AnnotatedString.Builder, raw: String, editing: IntRange) {
        val frontMatter = MarkdownStyles.frontMatterEnd(raw)
        if (frontMatter > 0) builder.addStyle(SpanStyle(color = Palette.textFaint, fontFamily = Faces.code), 0, frontMatter)
        val hidden = mutableListOf<IntRange>()
        for (span in MarkdownStyles.spans(raw)) {
            if (span.end <= frontMatter || span.start >= span.end) continue
            val start = span.start.coerceAtLeast(frontMatter)
            val end = span.end.coerceAtMost(raw.length)
            if (span.style == MarkdownStyle.SYNTAX && isHidden(start, end, editing)) hidden += start until end
            else builder.addStyle(styleOf(span.style), start, end)
        }
        hidden.forEach { range -> builder.addStyle(HIDDEN, range.first, range.last + 1) }
    }

    private fun bionic(builder: AnnotatedString.Builder, raw: String) {
        val frontMatter = MarkdownStyles.frontMatterEnd(raw)
        val code = MarkdownStyles.spans(raw).filter { it.style == MarkdownStyle.INLINE_CODE || it.style == MarkdownStyle.CODE_BLOCK }
        for (word in WORD.findAll(raw)) {
            val start = word.range.first
            if (start < frontMatter || code.any { start >= it.start && start < it.end }) continue
            val length = word.value.length
            val lead = if (length <= SHORT_WORD) 1 else (length + 1) / 2
            builder.addStyle(BIONIC_LEAD, start, start + lead)
            if (lead < length) builder.addStyle(BIONIC_REST, start + lead, start + length)
        }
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
        MarkdownStyle.CODE_LANGUAGE -> SpanStyle(fontFamily = Faces.code, color = look.accent, fontWeight = FontWeight.Bold)
        MarkdownStyle.CODE_KEYWORD -> SpanStyle(color = Palette.codeTint, fontWeight = FontWeight.Bold)
        MarkdownStyle.CODE_TYPE -> SpanStyle(color = Palette.navigation)
        MarkdownStyle.CODE_STRING -> SpanStyle(color = Palette.create)
        MarkdownStyle.CODE_NUMBER -> SpanStyle(color = Palette.edit)
        MarkdownStyle.CODE_COMMENT -> SpanStyle(color = Palette.textFaint, fontStyle = FontStyle.Italic)
        MarkdownStyle.CODE_CALL -> SpanStyle(color = Palette.view)
        MarkdownStyle.QUOTE -> SpanStyle(color = Palette.textMuted, fontStyle = FontStyle.Italic)
        MarkdownStyle.LIST_MARKER -> SpanStyle(color = look.accent, fontWeight = FontWeight.Bold)
        MarkdownStyle.TASK_DONE -> SpanStyle(color = Palette.textFaint, textDecoration = TextDecoration.LineThrough)
        MarkdownStyle.LINK, MarkdownStyle.WIKI_LINK -> SpanStyle(color = Palette.navigation)
        MarkdownStyle.SYNTAX -> SpanStyle(color = Palette.textFaint)
    }

    private class ImageMapping(private val images: List<InlineImage>) : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int = Pictures.collapsed(images, offset)

        override fun transformedToOriginal(offset: Int): Int = Pictures.expanded(images, offset)
    }

    internal companion object {
        fun collapse(raw: String, images: List<InlineImage>): String = if (images.isEmpty()) raw else buildString {
            var cursor = 0
            for (image in images) {
                append(raw, cursor, image.start)
                append(PLACEHOLDER)
                cursor = image.end
            }
            append(raw, cursor, raw.length)
        }

        fun listItems(collapsed: String): List<ListLine> = ListOutline.lines(collapsed).filter { collapsed.indexOf(PLACEHOLDER, it.start) !in it.start until it.end }

        private const val PLACEHOLDER = '▣'
        private const val PARAGRAPH_JOINT = '\u200B'
        private const val SHORT_WORD = 3
        private val WORD = Regex("\\p{L}[\\p{L}\\p{N}'’]*")
        private val HIDDEN = SpanStyle(color = Color.Transparent, fontSize = 0.01.sp, letterSpacing = 0.sp)
        private val DRAWN_MARKER = SpanStyle(color = Color.Transparent)
        private val HIDDEN_PLACEHOLDER = SpanStyle(color = Color.Transparent)
        private val BIONIC_LEAD = SpanStyle(fontWeight = FontWeight.Bold, color = Palette.textBright)
        private val BIONIC_REST = SpanStyle(color = Palette.textMuted)
        private const val MONO_ADVANCE = 0.6f
        private val LIST_LINE = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
        private val PICTURE_LINE = LineHeightStyle(LineHeightStyle.Alignment.Bottom, LineHeightStyle.Trim.None)
    }
}
