package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownImagesTest {
    private val picture = MarkdownImages.token("cat", ImageAlignment.CENTER, 240, "jpeg", "QUJDRA==")

    @Test
    fun tokenRoundTrips() {
        val text = "Intro\n$picture\nOutro"
        val image = MarkdownImages.find(text).single()
        assertEquals("cat", image.label)
        assertEquals(ImageAlignment.CENTER, image.alignment)
        assertEquals(240, image.width)
        assertEquals("jpeg", image.mime)
        assertEquals("QUJDRA==", image.data(text))
        assertEquals(picture, text.substring(image.start, image.end))
    }

    @Test
    fun obsidianWidthWithoutAlignmentStartsAtStart() {
        val text = "![|300](data:image/png;base64,AAAA)"
        val image = MarkdownImages.find(text).single()
        assertEquals(ImageAlignment.START, image.alignment)
        assertEquals(300, image.width)
        assertEquals("", image.label)
    }

    @Test
    fun rewriteChangesOnlyTheAlt() {
        val text = "a $picture b"
        val image = MarkdownImages.find(text).single()
        val moved = MarkdownImages.rewrite(text, image, ImageAlignment.END, 120)
        val again = MarkdownImages.find(moved).single()
        assertEquals(ImageAlignment.END, again.alignment)
        assertEquals(120, again.width)
        assertEquals("QUJDRA==", again.data(moved))
    }

    @Test
    fun twoImagesOnOneLineMakeOneRow() {
        val text = "Title\n$picture $picture\nText $picture after"
        val rows = MarkdownImages.rows(text)
        assertEquals(1, rows.size)
        assertEquals(2, rows.single().images.size)
    }

    @Test
    fun backspaceAfterAnImageRemovesTheWholeImage() {
        val old = "Hi\n$picture"
        val new = old.dropLast(1)
        val repair = MarkdownImages.protect(old, new)!!
        assertEquals("Hi\n", repair.text)
        assertEquals(3, repair.cursor)
    }

    @Test
    fun typingOutsideAnImageIsLeftAlone() {
        val old = "$picture\n"
        assertNull(MarkdownImages.protect(old, old + "x"))
    }

    @Test
    fun typingInsideAnImageLandsAfterIt() {
        val old = "$picture!"
        val inside = old.substring(0, 5) + "z" + old.substring(5)
        val repair = MarkdownImages.protect(old, inside)!!
        assertTrue(repair.text.startsWith(picture + "z"))
    }

    @Test
    fun movingDownPlacesThePictureBelowTheTargetLine() {
        val text = "One\n$picture\nTwo\nThree"
        val image = MarkdownImages.find(text).single()
        val moved = MarkdownImages.move(text, image, text.indexOf("Three"), isBelow = true)
        assertEquals("One\nTwo\nThree\n$picture", moved)
    }

    @Test
    fun movingUpPlacesThePictureAboveTheTargetLine() {
        val text = "One\nTwo\n$picture\nThree"
        val image = MarkdownImages.find(text).single()
        val moved = MarkdownImages.move(text, image, 0, isBelow = false)
        assertEquals("$picture\nOne\nTwo\nThree", moved)
    }

    @Test
    fun movingOntoItsOwnLineChangesNothing() {
        val text = "One\n$picture\nTwo"
        val image = MarkdownImages.find(text).single()
        assertEquals(text, MarkdownImages.move(text, image, image.start, isBelow = true))
    }
}
