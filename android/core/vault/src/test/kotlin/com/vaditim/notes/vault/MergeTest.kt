package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeTest {
    @Test
    fun elementsAreUnitedById() {
        val merged = Merge.page(Fixtures.page(listOf(Fixtures.stroke("e_A"))), Fixtures.page(listOf(Fixtures.stroke("e_B", order = 1))))
        assertEquals(listOf("e_A", "e_B"), merged.elements.map { it.id })
    }

    @Test
    fun tombstoneWinsOverANewerLiveCopy() {
        val dead = Fixtures.stroke("e_A", at = 1, deleted = true)
        val live = Fixtures.stroke("e_A", at = 9)
        assertTrue(Merge.element(dead, live).deleted)
        assertTrue(Merge.element(live, dead).deleted)
    }

    @Test
    fun latestEditWinsAndTiesBreakByDevice() {
        val older = Fixtures.text("e_T", "old", at = 1)
        val newer = Fixtures.text("e_T", "new", at = 2)
        assertEquals("new", Merge.element(older, newer).content)
        val ipad = Fixtures.text("e_T", "ipad", at = 3, device = "ipad-01")
        val phone = Fixtures.text("e_T", "phone", at = 3, device = "android-01")
        assertEquals(Merge.element(ipad, phone), Merge.element(phone, ipad))
    }

    @Test
    fun stampedExtentWinsAndUnstampedExtentsUnite() {
        val wide = Fixtures.page(extent = Extent(3, 1))
        val tall = Fixtures.page(extent = Extent(1, 2))
        assertEquals(Extent(3, 2), Merge.page(wide, tall).header.extent)
        val shrunk = tall.copy(header = tall.header.copy(extentUpdated = Fixtures.time(5)))
        assertEquals(Extent(1, 2), Merge.page(wide, shrunk).header.extent)
    }
}
