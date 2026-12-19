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
}
