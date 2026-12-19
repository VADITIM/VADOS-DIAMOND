package com.vaditim.notes.graph

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GraphSimulation(val count: Int, private val edges: List<Pair<Int, Int>>, seeds: Map<Int, Pair<Float, Float>> = emptyMap()) {
    val x = FloatArray(count)
    val y = FloatArray(count)
    private val velocityX = FloatArray(count)
    private val velocityY = FloatArray(count)
    private val degrees = IntArray(count)
    var pinned = -1
    var alpha = 1f
        private set
    var alphaTarget = 0f
    var linkDistance = DEFAULT_LINK_DISTANCE
    var repel = DEFAULT_REPEL

    val isSettled: Boolean get() = alpha < ALPHA_MINIMUM && alphaTarget == 0f

    init {
        edges.forEach { (from, to) ->
            degrees[from]++
            degrees[to]++
        }
        for (index in 0 until count) {
            val seed = seeds[index]
            if (seed != null) {
                x[index] = seed.first
                y[index] = seed.second
            } else {
                val radius = SEED_RADIUS * sqrt(0.5f + index)
                val angle = index * GOLDEN_ANGLE
                x[index] = radius * cos(angle).toFloat()
                y[index] = radius * sin(angle).toFloat()
            }
        }
        if (seeds.isNotEmpty()) alpha = REHEAT
    }

    fun degree(index: Int): Int = degrees[index]

    fun reheat(to: Float = REHEAT) {
        alpha = maxOf(alpha, to)
    }

    fun place(index: Int, atX: Float, atY: Float) {
        x[index] = atX
        y[index] = atY
        velocityX[index] = 0f
        velocityY[index] = 0f
    }

    fun tick() {
        alpha += (alphaTarget - alpha) * ALPHA_DECAY
        if (alpha < ALPHA_MINIMUM && alphaTarget == 0f) return
        linkForce()
        repelForce()
        centreForce()
        for (index in 0 until count) {
            if (index == pinned) {
                velocityX[index] = 0f
                velocityY[index] = 0f
                continue
            }
            velocityX[index] *= VELOCITY_KEEP
            velocityY[index] *= VELOCITY_KEEP
            x[index] += velocityX[index]
            y[index] += velocityY[index]
        }
    }

    private fun linkForce() {
        edges.forEach { (from, to) ->
            var deltaX = x[to] + velocityX[to] - x[from] - velocityX[from]
            var deltaY = y[to] + velocityY[to] - y[from] - velocityY[from]
            if (deltaX == 0f && deltaY == 0f) deltaX = JIGGLE
            val length = sqrt(deltaX * deltaX + deltaY * deltaY)
            val strength = 1f / minOf(degrees[from], degrees[to]).coerceAtLeast(1)
            val pull = (length - linkDistance) / length * alpha * strength
            deltaX *= pull
            deltaY *= pull
            val bias = degrees[from].toFloat() / (degrees[from] + degrees[to])
            velocityX[to] -= deltaX * bias
            velocityY[to] -= deltaY * bias
            velocityX[from] += deltaX * (1f - bias)
            velocityY[from] += deltaY * (1f - bias)
        }
    }

    private fun repelForce() {
        for (first in 0 until count) {
            for (second in first + 1 until count) {
                var deltaX = x[second] - x[first]
                var deltaY = y[second] - y[first]
                var distanceSquared = deltaX * deltaX + deltaY * deltaY
                if (distanceSquared > REPEL_REACH * REPEL_REACH) continue
                if (distanceSquared < 1f) {
                    deltaX = JIGGLE * (first - second)
                    deltaY = JIGGLE
                    distanceSquared = 1f
                }
                val weight = -repel * alpha / distanceSquared
                velocityX[first] += deltaX * weight
                velocityY[first] += deltaY * weight
                velocityX[second] -= deltaX * weight
                velocityY[second] -= deltaY * weight
            }
        }
    }

    private fun centreForce() {
        for (index in 0 until count) {
            velocityX[index] -= x[index] * CENTRE_STRENGTH * alpha
            velocityY[index] -= y[index] * CENTRE_STRENGTH * alpha
        }
    }

    fun bounds(): FloatArray {
        if (count == 0) return floatArrayOf(-1f, -1f, 1f, 1f)
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (index in 0 until count) {
            left = minOf(left, x[index])
            top = minOf(top, y[index])
            right = maxOf(right, x[index])
            bottom = maxOf(bottom, y[index])
        }
        return floatArrayOf(left, top, right, bottom)
    }

    companion object {
        const val DEFAULT_LINK_DISTANCE = 70f
        const val DEFAULT_REPEL = 260f
        const val REHEAT = 0.35f
        const val DRAG_HEAT = 0.25f
        const val SHAKE = 0.9f
        private const val ALPHA_MINIMUM = 0.002f
        private const val ALPHA_DECAY = 0.0228f
        private const val VELOCITY_KEEP = 0.6f
        private const val CENTRE_STRENGTH = 0.07f
        private const val REPEL_REACH = 900f
        private const val SEED_RADIUS = 18f
        private const val JIGGLE = 0.01f
        private val GOLDEN_ANGLE = PI * (3 - sqrt(5.0))
    }
}
