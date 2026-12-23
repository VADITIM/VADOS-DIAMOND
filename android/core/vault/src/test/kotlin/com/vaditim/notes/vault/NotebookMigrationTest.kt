package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class NotebookMigrationTest {
    @Test
    fun convertsNotebooksToFoldersAndPagesToCanvasNotes() {
        val directory = Files.createTempDirectory("migration").toFile()
        val source = directory.resolve("source")
        val parent = source.resolve("notebooks/nb_A").also { it.resolve("pages").mkdirs() }
        parent.resolve("notebook.json").writeText("""{"deleted":false,"device":"d","id":"nb_A","order":0,"schema_version":1,"title":"Parent","updated":"2026-11-02T21:07:46.231Z"}""")
        val child = source.resolve("notebooks/nb_B").also { it.resolve("pages").mkdirs() }
        child.resolve("notebook.json").writeText("""{"deleted":false,"device":"d","id":"nb_B","order":1,"parent":"nb_A","schema_version":1,"title":"Child","updated":"2026-11-02T21:07:46.231Z"}""")
        child.resolve("pages/p_1.json").writeText("""{"deleted":false,"device":"d","extent":{"cols":1,"rows":1},"id":"p_1","notebook":"nb_B","order":0,"schema_version":1,"title":"Note 1","updated":"2026-11-04T22:53:57.796Z","elements":[]}""")
        source.resolve("assets").mkdirs()
        source.resolve("assets/abc").writeText("x")
        val vault = directory.resolve("vault")

        val report = NotebookMigration.migrate(source, vault, vault)

        assertEquals(2, report.folders)
        assertEquals(1, report.notes)
        val note = vault.resolve("Parent/Child/Note 1.vnote")
        assertTrue(note.isFile)
        val page = PageCodec.decodePage(note.readText())
        assertEquals(Page.VAULT_SCHEMA_VERSION, page.header.schemaVersion)
        assertEquals(null, page.header.notebook)
        assertTrue(File(vault, ".vados/assets/abc").isFile)
    }
}
