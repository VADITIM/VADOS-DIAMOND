package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class CreatedRecordTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var now = Instant.parse("2026-12-01T10:00:00Z")

    private fun vault() = Vault(folder.root, "test") { now }

    @Test
    fun createdSurvivesEditsRenamesAndMoves() {
        val vault = vault()
        val first = now
        val parent = vault.createFolder(VaultPath.ROOT, "Physics")
        val note = vault.createTextNote(parent, "One")
        now = Instant.parse("2026-12-05T10:00:00Z")
        vault.writeText(note, "changed")
        assertEquals(first, vault.created(note))
        val renamed = vault.rename(note, "Two")
        assertEquals(first, vault.created(renamed))
        val folderRenamed = vault.rename(parent, "Chemistry")
        assertEquals(first, vault().created(folderRenamed.child("Two.md")))
        assertEquals(first, vault.created(vault.move(folderRenamed.child("Two.md"), VaultPath.ROOT)))
    }

    @Test
    fun olderNoteKeepsItsEarliestKnownDate() {
        val file = File(folder.root, "Old.md").apply { writeText("old") }
        val known = Instant.parse("2026-11-01T08:00:00Z")
        file.setLastModified(known.toEpochMilli())
        val vault = vault()
        assertEquals(known, vault.created(VaultPath("Old.md")))
        vault.writeText(VaultPath("Old.md"), "new")
        assertEquals(known, vault.created(VaultPath("Old.md")))
    }

    @Test
    fun canvasReadsItsPageIdentifier() {
        val vault = vault()
        val note = vault.createCanvasNote(VaultPath.ROOT, "Page")
        assertEquals(now, vault.created(note))
    }

    @Test
    fun restoredNoteKeepsItsDate() {
        val vault = vault()
        val first = now
        val note = vault.createTextNote(VaultPath.ROOT, "One")
        now = Instant.parse("2026-12-06T10:00:00Z")
        assertEquals(first, vault.created(vault.restore(vault.delete(note))))
    }
}
