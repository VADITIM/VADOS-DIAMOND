package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LinkGraphTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun vault() = Vault(temporary.newFolder("vault"), "android-01") { Fixtures.time(1) }

    @Test
    fun readsWikiLinksAliasesHeadingsAndMarkdownLinks() {
        val text = "See [[Waves]], [[Optics/Lenses|lenses]], [[Light#Speed]], ![[Diagram]] and [notes](Deep%20Dive.md#top) or [site](https://example.com)."
        assertEquals(listOf("Waves", "Optics/Lenses", "Light", "Diagram", "Deep Dive.md"), Links.targets(text))
    }

    @Test
    fun ignoresLinksInsideCode() {
        val text = "Real [[One]]\n```\n[[Fenced]]\n```\nand `[[Inline]]`"
        assertEquals(listOf("One"), Links.targets(text))
    }

    @Test
    fun resolvesByPathThenByNameAndKeepsUnresolvedTargets() {
        val vault = vault()
        val physics = vault.createFolder(VaultPath.ROOT, "Physics")
        val optics = vault.createFolder(physics, "Optics")
        vault.createTextNote(optics, "Lenses", "Back to [[Waves]]")
        vault.createTextNote(physics, "Waves", "Uses [[Optics/Lenses]] and [[Nowhere]]")
        vault.createTextNote(physics, "Alone", "")
        val graph = vault.linkGraph(physics)
        val names = graph.nodes.map { it.name }
        assertEquals(4, graph.nodes.size)
        assertTrue("Nowhere" in names)
        val waves = names.indexOf("Waves")
        val lenses = names.indexOf("Lenses")
        val nowhere = names.indexOf("Nowhere")
        assertEquals(setOf(lenses, nowhere), graph.neighbours(waves))
        assertEquals(2, graph.edges.size)
        assertTrue(graph.nodes[nowhere].isUnresolved)
        assertEquals(0, graph.degrees[names.indexOf("Alone")])
    }

    @Test
    fun canvasTextLinksCount() {
        val vault = vault()
        val target = vault.createTextNote(VaultPath.ROOT, "Target", "")
        val canvas = vault.createCanvasNote(VaultPath.ROOT, "Board")
        vault.writePage(canvas, Fixtures.page(listOf(Fixtures.text("t_1", "links to [[Target]]"))))
        val graph = vault.linkGraph()
        val names = graph.nodes.map { it.name }
        assertEquals(listOf(GraphEdge(minOf(names.indexOf("Board"), names.indexOf("Target")), maxOf(names.indexOf("Board"), names.indexOf("Target")))), graph.edges)
        assertEquals(target, graph.nodes[names.indexOf("Target")].path)
    }
}
