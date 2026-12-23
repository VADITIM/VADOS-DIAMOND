package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListOutlineTest {
    private fun levels(text: String) = ListOutline.lines(text).filter { !it.isContinuation }.map { it.level }

    @Test
    fun levelsFollowTheIndentation() {
        assertEquals(listOf(0, 1, 2, 1, 0), levels("- a\n    - b\n        - c\n    - d\n- e"))
        assertEquals(listOf(0, 1, 2), levels("- a\n  - b\n    - c"))
        assertEquals(listOf(0, 1), levels("- a\n\t- b"))
    }

    @Test
    fun itemIndentedOnItsOwnStillShowsItsDepth() {
        assertEquals(listOf(1), levels("    - a"))
    }

    @Test
    fun linesUnderAnItemBelongToItUntilABlankLine() {
        val lines = ListOutline.lines("1. first\nbeneath\n\napart")
        assertEquals(listOf(false, true), lines.map { it.isContinuation })
        assertEquals(3, lines[1].columns)
        assertEquals(1, ListOutline.lines("- a\n# heading").size)
        assertEquals(1, ListOutline.lines("- a\n---").size)
    }

    @Test
    fun codeAndFrontMatterHoldNoItems() {
        assertTrue(ListOutline.lines("---\n- a\n---\n```\n- b\n```\n").isEmpty())
    }

    @Test
    fun numeralsChangeByLevel() {
        assertEquals("4", ListOutline.numeral(4, 0))
        assertEquals("IV", ListOutline.numeral(4, 1))
        assertEquals("xiv", ListOutline.numeral(14, 2))
        assertEquals("ix", ListOutline.numeral(9, 5))
        assertEquals("0", ListOutline.numeral(0, 1))
    }

    @Test
    fun bulletsRunThroughSixShapes() {
        assertEquals(BulletShape.entries, (0..5).map(BulletShape::ofLevel))
        assertEquals(BulletShape.FILLED_DOT, BulletShape.ofLevel(6))
    }

    @Test
    fun nextNumberContinuesTheSameDepth() {
        val text = "1. a\n    1. x\n    2. y\n9. b\n    9. z"
        assertEquals(1, ListOutline.numberAt(text, text.indexOf("    1. x")))
        assertEquals(2, ListOutline.numberAt(text, text.indexOf("    2. y")))
        assertEquals(2, ListOutline.numberAt(text, text.indexOf("9. b")))
        assertEquals(1, ListOutline.numberAt(text, text.indexOf("    9. z")))
        val apart = "3. a\n\ntext\n\n7. b"
        assertEquals(1, ListOutline.numberAt(apart, apart.indexOf("7. b")))
    }
}
