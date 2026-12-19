package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VaultTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun vault() = Vault(temporary.newFolder("vault"), "android-01") { Fixtures.time(1) }

    @Test
    fun foldersComeFirstThenNotesInNaturalOrder() {
        val vault = vault()
        vault.createTextNote(VaultPath.ROOT, "Lecture 10")
        vault.createCanvasNote(VaultPath.ROOT, "Lecture 2")
        vault.createFolder(VaultPath.ROOT, "zeta")
        vault.createFolder(VaultPath.ROOT, "Alpha")
        File(vault.root, "photo.png").writeBytes(byteArrayOf(1, 2, 3))
        File(vault.root, ".obsidian").mkdirs()
        assertEquals(listOf("Alpha", "zeta", "Lecture 2", "Lecture 10", "photo.png"), vault.list().map { it.name })
        val kinds = vault.list().filterIsInstance<VaultEntry.Note>().map { it.kind }
        assertEquals(listOf(NoteKind.CANVAS, NoteKind.TEXT), kinds)
    }

    @Test
    fun textNotesArePlainMarkdownFiles() {
        val vault = vault()
        val path = vault.createTextNote(VaultPath.ROOT, "Ideas", "# Ideas\n\n- one\n")
        assertEquals("Ideas.md", path.value)
        assertEquals("# Ideas\n\n- one\n", File(vault.root, "Ideas.md").readText())
    }

    @Test
    fun canvasNotesAreVersionTwoPages() {
        val vault = vault()
        val path = vault.createCanvasNote(VaultPath.ROOT, "Sketch")
        val page = vault.readPage(path)
        assertEquals(Page.VAULT_SCHEMA_VERSION, page.header.schemaVersion)
        assertTrue(Identifier.hasPrefix(Identifier.PAGE_PREFIX, page.id))
        val drawn = page.replacing(Fixtures.stroke("e_A"))
        vault.writePage(path, drawn)
        assertEquals(drawn.elements, vault.readPage(path).elements)
    }

    @Test
    fun namesClashIntoNumberedCopies() {
        val vault = vault()
        vault.createTextNote(VaultPath.ROOT, "Note")
        assertEquals("Note 2.md", vault.createTextNote(VaultPath.ROOT, "Note").value)
        assertEquals("Note.vnote", vault.createCanvasNote(VaultPath.ROOT, "Note").value)
    }

    @Test
    fun renameAndMoveKeepTheExtensionAndTheContent() {
        val vault = vault()
        val folder = vault.createFolder(VaultPath.ROOT, "Lectures")
        val note = vault.createTextNote(VaultPath.ROOT, "Draft", "text")
        val renamed = vault.rename(note, "Final")
        assertEquals("Final.md", renamed.value)
        val moved = vault.move(renamed, folder)
        assertEquals("Lectures/Final.md", moved.value)
        assertEquals("text", vault.readText(moved))
    }

    @Test
    fun aFolderCannotMoveIntoItself() {
        val vault = vault()
        val outer = vault.createFolder(VaultPath.ROOT, "Outer")
        val inner = vault.createFolder(outer, "Inner")
        try {
            vault.move(outer, inner)
            throw AssertionError("moved into itself")
        } catch (expected: java.io.IOException) {
            assertTrue(vault.exists(inner))
        }
    }

    @Test
    fun deleteGoesToTheTrashAndRestores() {
        val vault = vault()
        val folder = vault.createFolder(VaultPath.ROOT, "Old")
        vault.createTextNote(folder, "Inside", "kept")
        val receipt = vault.delete(folder)
        assertFalse(vault.exists(folder))
        assertTrue(vault.list().isEmpty())
        val restored = vault.restore(receipt)
        assertEquals("kept", vault.readText(restored.child("Inside.md")))
    }

    @Test
    fun searchFindsNotesAndFoldersAtAnyDepth() {
        val vault = vault()
        val folder = vault.createFolder(VaultPath.ROOT, "Physics")
        vault.createTextNote(folder, "Waves")
        vault.createCanvasNote(vault.createFolder(folder, "Optics"), "Wave sketch")
        assertEquals(listOf("Waves", "Wave sketch"), vault.search("wave").map { it.name })
    }

    @Test
    fun invalidNamesAreCleaned() {
        assertFalse(FileNames.isValid("a/b"))
        assertFalse(FileNames.isValid(".hidden"))
        assertEquals("ab", FileNames.cleaned("a/b"))
        assertEquals("Untitled.md", vault().createTextNote(VaultPath.ROOT, "///").value)
    }

    @Test
    fun searchFindsNamesAndTextNoteContent() {
        val vault = vault()
        vault.createTextNote(VaultPath.ROOT, "Waves", "A wave carries energy")
        vault.createTextNote(VaultPath.ROOT, "Energy budget", "")
        vault.createTextNote(VaultPath.ROOT, "Other", "nothing here")
        assertEquals(listOf("Energy budget", "Waves"), vault.search("energy").map { it.name }.sorted())
    }

    @Test
    fun trashListsDeletedEntriesNewestFirstAndRestoresThem() {
        val vault = vault()
        val folder = vault.createFolder(VaultPath.ROOT, "Physics")
        val first = vault.createTextNote(folder, "Energy", "joules")
        val second = vault.createCanvasNote(folder, "Sketch")
        vault.delete(first)
        vault.delete(second)
        val trashed = vault.trashed()
        assertEquals(listOf(second, first), trashed.map { it.receipt.original })
        assertTrue(trashed[0].deletedAt > trashed[1].deletedAt)
        val restored = vault.restore(trashed[1].receipt)
        assertEquals(first, restored)
        assertEquals("joules", vault.readText(restored))
        assertEquals(listOf(second), vault.trashed().map { it.receipt.original })
    }

    @Test
    fun trashRestoresIntoAnotherFolderAndPurges() {
        val vault = vault()
        val folder = vault.createFolder(VaultPath.ROOT, "Physics")
        val note = vault.createTextNote(folder, "Energy")
        vault.delete(note)
        val restored = vault.restore(vault.trashed().single().receipt, into = VaultPath.ROOT)
        assertEquals(VaultPath("Energy.md"), restored)
        vault.delete(restored)
        vault.purge(vault.trashed().single().receipt)
        assertTrue(vault.trashed().isEmpty())
    }

    @Test
    fun renamingAFolderKeepsEverythingInside() {
        val vault = vault()
        val folder = vault.createFolder(VaultPath.ROOT, "Physics")
        vault.createTextNote(folder, "Energy", "joules")
        val renamed = vault.rename(folder, "physics")
        assertEquals(VaultPath("physics"), renamed)
        assertEquals("joules", vault.readText(renamed.child("Energy.md")))
        assertFalse(File(vault.root, ".Physics.renaming").exists())
    }
}
