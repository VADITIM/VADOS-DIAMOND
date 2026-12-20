package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class SupportTest {
    @Test
    fun naturalOrderComparesNumbersByValue() {
        assertEquals(listOf("a1", "A2", "a10", "b"), listOf("a10", "b", "A2", "a1").sortedWith(NaturalOrder))
    }

    @Test
    fun identifiersCarryTheirCreationTime() {
        val date = Instant.parse("2026-12-18T10:00:00.123Z")
        val identifier = Identifier.make(Identifier.PAGE_PREFIX, date)
        assertEquals(28, identifier.length)
        assertEquals(date, Identifier.creationDate(identifier))
    }

    @Test
    fun strokesAreRoundedAndThinned() {
        val points = listOf(Point(0.004, 0.0), Point(0.05, 0.0), Point(0.3, 0.0), Point(0.31, 0.0), Point(1.0, 1.0))
        assertEquals(listOf(Point(0.0, 0.0), Point(0.3, 0.0), Point(1.0, 1.0)), StrokeGeometry.thinned(points))
    }

    @Test
    fun markdownStylesHeadingsEmphasisAndCode() {
        val text = "# Title\nSome **bold** and *italic* and `co*de*`\n```\nlet x = 1\n```\n- [x] done"
        val styles = MarkdownStyles.spans(text).map { it.style }.toSet()
        assertTrue(MarkdownStyle.HEADING_ONE in styles)
        assertTrue(MarkdownStyle.BOLD in styles)
        assertTrue(MarkdownStyle.ITALIC in styles)
        assertTrue(MarkdownStyle.INLINE_CODE in styles)
        assertTrue(MarkdownStyle.CODE_BLOCK in styles)
        assertTrue(MarkdownStyle.TASK_DONE in styles)
        val italic = MarkdownStyles.spans(text).filter { it.style == MarkdownStyle.ITALIC }
        assertEquals(listOf("*italic*"), italic.map { text.substring(it.start, it.end) })
    }

    @Test
    fun frontMatterIsFound() {
        val text = "---\nvados-color: \"#FFDD1B\"\n---\n# Body"
        assertEquals("# Body", text.substring(MarkdownStyles.frontMatterEnd(text)))
    }

    @Test
    fun sharedTokensAreRead() {
        val tokens = Tokens.parse(File(System.getProperty("tokens.path")).readText())
        assertEquals(0xFFFFDD1BL, tokens.color("palette.accent"))
        assertEquals(0xEB181818L, tokens.color("palette.panel"))
        assertEquals(240, tokens.duration("overlay_enter"))
        assertEquals(listOf(0.34f, 1.56f, 0.64f, 1.0f), tokens.curve("back_out"))
    }

    @Test
    fun codeBlocksHighlightTheirLanguage() {
        val text = "```kotlin\nval name = \"diamond\" // seed\nfun size(): Int = 42\n```\nafter"
        val spans = MarkdownStyles.spans(text)
        fun styled(style: MarkdownStyle) = spans.filter { it.style == style }.map { text.substring(it.start, it.end) }
        assertEquals(listOf("kotlin"), styled(MarkdownStyle.CODE_LANGUAGE))
        assertEquals(listOf("val", "fun"), styled(MarkdownStyle.CODE_KEYWORD))
        assertEquals(listOf("\"diamond\""), styled(MarkdownStyle.CODE_STRING))
        assertEquals(listOf("// seed"), styled(MarkdownStyle.CODE_COMMENT))
        assertEquals(listOf("Int"), styled(MarkdownStyle.CODE_TYPE))
        assertEquals(listOf("42"), styled(MarkdownStyle.CODE_NUMBER))
        assertEquals(listOf("size"), styled(MarkdownStyle.CODE_CALL))
        assertEquals(1, spans.count { it.style == MarkdownStyle.CODE_BLOCK })
    }

    @Test
    fun codeBlockCommentsSpanLines() {
        val text = "```js\n/* one\ntwo */ let\n```"
        val comments = MarkdownStyles.spans(text).filter { it.style == MarkdownStyle.CODE_COMMENT }.map { text.substring(it.start, it.end) }
        assertEquals(listOf("/* one", "two */"), comments)
    }

    @Test
    fun trailsShowTheLastTwoFoldersAndADotPerHiddenOne() {
        assertEquals("Cloud", VaultPath.ROOT.trail())
        assertEquals("d", VaultPath("d").trail())
        assertEquals("d / e", VaultPath("d/e").trail())
        assertEquals("... / d / e", VaultPath("a/b/c/d/e").trail())
    }
}
