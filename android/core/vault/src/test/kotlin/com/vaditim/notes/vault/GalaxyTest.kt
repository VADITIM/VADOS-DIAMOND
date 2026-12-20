package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class GalaxyTest {
    private val nodes = listOf(
        GraphNode(VaultPath("work/plan.md"), "plan", NoteKind.TEXT, 4000),
        GraphNode(VaultPath("work/sketch.vnote"), "sketch", NoteKind.CANVAS, 200),
        GraphNode(VaultPath("home/list.md"), "list", NoteKind.TEXT, 900),
        GraphNode(VaultPath("loose.md"), "loose", NoteKind.TEXT, 50),
        GraphNode(null, "missing", null),
    )
    private val links = listOf(0 to 1, 1 to 4)

    @Test
    fun groupsByTopFolderKindAndLinks() {
        val (folders, folderNames) = Galaxy.groups(nodes, links, GalaxyGrouping.FOLDER, VaultPath.ROOT)
        assertEquals(listOf("work", "work", "home", "Cloud", "Unresolved"), folders.map { folderNames[it] })
        val (kinds, kindNames) = Galaxy.groups(nodes, links, GalaxyGrouping.KIND, VaultPath.ROOT)
        assertEquals(listOf("Text notes", "Canvas notes", "Text notes", "Text notes", "Unresolved"), kinds.map { kindNames[it] })
        val (linked, linkedNames) = Galaxy.groups(nodes, links, GalaxyGrouping.LINKS, VaultPath.ROOT)
        assertEquals(listOf("sketch", "sketch", "Unlinked", "Unlinked", "sketch"), linked.map { linkedNames[it] })
    }

    @Test
    fun clustersDoNotOverlapAndHeaviestSitsAtTheCentre() {
        val (clusterOf, names) = Galaxy.groups(nodes, links, GalaxyGrouping.FOLDER, VaultPath.ROOT)
        val layout = Galaxy.layout(nodes, clusterOf, names)
        val heaviest = layout.clusters.maxByOrNull { it.weight }!!
        assertEquals(0f, hypot(heaviest.x, heaviest.y), 0.001f)
        for (first in layout.clusters) for (second in layout.clusters) {
            if (first === second) continue
            assertTrue(hypot(first.x - second.x, first.y - second.y) >= first.radius + second.radius)
        }
        assertTrue(layout.sizes[0] > layout.sizes[3])
    }

    @Test
    fun motionSettlesOnTheTargetsAndReducedMotionSnaps() {
        val (clusterOf, names) = Galaxy.groups(nodes, links, GalaxyGrouping.KIND, VaultPath.ROOT)
        val layout = Galaxy.layout(nodes, clusterOf, names)
        val snapped = GalaxyMotion(nodes.size, FloatArray(nodes.size), FloatArray(nodes.size))
        snapped.step(layout, 0.016f, isReduced = true)
        assertEquals(layout.targetX.toList(), snapped.x.toList())
        val moving = GalaxyMotion(nodes.size, FloatArray(nodes.size), FloatArray(nodes.size))
        repeat(120) { moving.step(layout, 0.016f, isReduced = false) }
        val cluster = layout.clusters[clusterOf[0]]
        val wanted = hypot(layout.targetX[0] - cluster.x, layout.targetY[0] - cluster.y)
        assertEquals(wanted, hypot(moving.x[0] - cluster.x, moving.y[0] - cluster.y), 1.5f)
    }
}
