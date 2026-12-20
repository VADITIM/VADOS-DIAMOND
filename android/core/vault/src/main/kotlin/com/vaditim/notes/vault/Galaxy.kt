package com.vaditim.notes.vault

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class GalaxyGrouping { FOLDER, KIND, LINKS }

data class GalaxyCluster(val name: String, val members: IntArray, val weight: Long, val x: Float, val y: Float, val radius: Float)

class GalaxyLayout(val clusterOf: IntArray, val clusters: List<GalaxyCluster>, val targetX: FloatArray, val targetY: FloatArray, val sizes: FloatArray)

object Galaxy {
    const val GOLDEN_ANGLE = 2.39996323f
    const val NODE_SMALLEST = 3f
    const val NODE_LARGEST = 16f
    private const val MEMBER_SPACING = 2.6f
    private const val CLUSTER_GAP = 46f
    private const val ARM_TWIST = 0.9f
    private const val LENGTH_FLOOR = 40.0

    fun groups(nodes: List<GraphNode>, links: List<Pair<Int, Int>>, grouping: GalaxyGrouping, scope: VaultPath): Pair<IntArray, List<String>> {
        val names = mutableListOf<String>()
        val byName = HashMap<String, Int>()
        fun group(name: String): Int = byName.getOrPut(name) { names += name; names.lastIndex }
        val assigned = when (grouping) {
            GalaxyGrouping.FOLDER -> IntArray(nodes.size) { index ->
                val path = nodes[index].path
                if (path == null) group("Unresolved") else {
                    val inside = path.value.removePrefix(scope.value).trimStart('/').split('/')
                    group(if (inside.size > 1) inside.first() else scope.fileName.ifEmpty { "Cloud" })
                }
            }
            GalaxyGrouping.KIND -> IntArray(nodes.size) { index ->
                group(when (nodes[index].kind) {
                    NoteKind.TEXT -> "Text notes"
                    NoteKind.CANVAS -> "Canvas notes"
                    null -> "Unresolved"
                })
            }
            GalaxyGrouping.LINKS -> communities(nodes.size, links).let { found ->
                val sizes = found.toList().groupingBy { it }.eachCount()
                IntArray(nodes.size) { index ->
                    val community = found[index]
                    if ((sizes[community] ?: 0) == 1) group("Unlinked") else group(nodes[hubOf(found, community, links)].name)
                }
            }
        }
        return assigned to names
    }

    fun layout(nodes: List<GraphNode>, clusterOf: IntArray, names: List<String>): GalaxyLayout {
        val sizes = FloatArray(nodes.size) { index -> sizeOf(nodes[index].length) }
        val members = names.indices.map { cluster -> nodes.indices.filter { clusterOf[it] == cluster }.sortedByDescending { nodes[it].length } }
        val order = names.indices.filter { members[it].isNotEmpty() }.sortedByDescending { cluster -> members[cluster].sumOf { nodes[it].length.toLong() } }
        val targetX = FloatArray(nodes.size)
        val targetY = FloatArray(nodes.size)
        val radii = FloatArray(names.size)
        for (cluster in order) {
            var spread = 0f
            members[cluster].forEachIndexed { place, index ->
                val distance = MEMBER_SPACING * NODE_LARGEST * 0.5f * sqrt(place.toFloat())
                val angle = place * GOLDEN_ANGLE + ARM_TWIST * ln(1f + distance)
                targetX[index] = cos(angle) * distance
                targetY[index] = sin(angle) * distance
                spread = max(spread, distance + sizes[index])
            }
            radii[cluster] = max(spread, NODE_LARGEST)
        }
        val centres = Array(names.size) { 0f to 0f }
        var ring = 0f
        order.forEachIndexed { place, cluster ->
            if (place == 0) {
                ring = radii[cluster]
                return@forEachIndexed
            }
            val angle = place * GOLDEN_ANGLE
            var distance = ring + radii[cluster] + CLUSTER_GAP
            while (order.take(place).any { other ->
                    val (otherX, otherY) = centres[other]
                    val gapX = cos(angle) * distance - otherX
                    val gapY = sin(angle) * distance - otherY
                    sqrt(gapX * gapX + gapY * gapY) < radii[other] + radii[cluster] + CLUSTER_GAP
                }) distance += CLUSTER_GAP / 2f
            centres[cluster] = cos(angle) * distance to sin(angle) * distance
        }
        val clusters = names.indices.map { cluster ->
            val (centreX, centreY) = centres[cluster]
            members[cluster].forEach { index ->
                targetX[index] += centreX
                targetY[index] += centreY
            }
            GalaxyCluster(names[cluster], members[cluster].toIntArray(), members[cluster].sumOf { nodes[it].length.toLong() }, centreX, centreY, radii[cluster])
        }
        return GalaxyLayout(clusterOf, clusters, targetX, targetY, sizes)
    }

    fun sizeOf(length: Int): Float {
        val share = (ln(max(length.toDouble(), LENGTH_FLOOR) / LENGTH_FLOOR) / ln(LARGEST_LENGTH / LENGTH_FLOOR)).coerceIn(0.0, 1.0)
        return NODE_SMALLEST + (NODE_LARGEST - NODE_SMALLEST) * share.toFloat()
    }

    private const val LARGEST_LENGTH = 40000.0

    private fun communities(count: Int, links: List<Pair<Int, Int>>): IntArray {
        val parent = IntArray(count) { it }
        fun root(index: Int): Int {
            var current = index
            while (parent[current] != current) {
                parent[current] = parent[parent[current]]
                current = parent[current]
            }
            return current
        }
        links.forEach { (from, to) -> parent[root(from)] = root(to) }
        return IntArray(count) { root(it) }
    }

    private fun hubOf(found: IntArray, community: Int, links: List<Pair<Int, Int>>): Int {
        val degree = HashMap<Int, Int>()
        links.forEach { (from, to) ->
            if (found[from] == community) degree[from] = (degree[from] ?: 0) + 1
            if (found[to] == community) degree[to] = (degree[to] ?: 0) + 1
        }
        return degree.maxByOrNull { it.value }?.key ?: found.indexOfFirst { it == community }
    }
}

class GalaxyMotion(count: Int, seedX: FloatArray, seedY: FloatArray) {
    val x = seedX.copyOf(count)
    val y = seedY.copyOf(count)
    private val velocityX = FloatArray(count)
    private val velocityY = FloatArray(count)
    var turn = 0f
        private set

    fun step(layout: GalaxyLayout, seconds: Float, isReduced: Boolean) {
        if (isReduced) {
            layout.targetX.copyInto(x)
            layout.targetY.copyInto(y)
            return
        }
        turn += seconds
        val damping = exp(-DAMPING * seconds)
        for (index in x.indices) {
            val cluster = layout.clusters[layout.clusterOf[index]]
            val offsetX = layout.targetX[index] - cluster.x
            val offsetY = layout.targetY[index] - cluster.y
            val distance = sqrt(offsetX * offsetX + offsetY * offsetY)
            val angle = turn * DRIFT / sqrt(1f + distance / DRIFT_SCALE)
            val wantX = cluster.x + offsetX * cos(angle) - offsetY * sin(angle)
            val wantY = cluster.y + offsetX * sin(angle) + offsetY * cos(angle)
            velocityX[index] = (velocityX[index] + (wantX - x[index]) * STIFFNESS * seconds) * damping
            velocityY[index] = (velocityY[index] + (wantY - y[index]) * STIFFNESS * seconds) * damping
            x[index] += velocityX[index] * seconds
            y[index] += velocityY[index] * seconds
        }
    }

    fun scatter(radius: Float) {
        for (index in x.indices) {
            val angle = index * Galaxy.GOLDEN_ANGLE
            val reach = radius * sqrt((index + 0.5f) / x.size)
            x[index] = cos(angle) * reach
            y[index] = sin(angle) * reach
        }
    }

    companion object {
        const val STIFFNESS = 38f
        const val DAMPING = 7f
        const val DRIFT = (2 * PI / 90).toFloat()
        const val DRIFT_SCALE = 30f
    }
}
