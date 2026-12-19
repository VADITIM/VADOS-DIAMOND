package com.vaditim.notes.vault

import kotlin.math.hypot
import kotlin.math.roundToLong

object StrokeGeometry {
    const val POINT_PRECISION = 100.0
    const val MINIMUM_SPACING = 0.15

    fun rounded(point: Point): Point = Point(round(point.x), round(point.y))

    fun round(value: Double): Double = (value * POINT_PRECISION).roundToLong() / POINT_PRECISION

    fun thinned(points: List<Point>, spacing: Double = MINIMUM_SPACING): List<Point> {
        if (points.size < 3) return points.map(::rounded)
        val kept = mutableListOf(rounded(points.first()))
        for (index in 1 until points.size - 1) {
            val point = points[index]
            val last = kept.last()
            if (hypot(point.x - last.x, point.y - last.y) >= spacing) kept += rounded(point)
        }
        kept += rounded(points.last())
        return kept
    }

    fun distanceToSegment(point: Point, start: Point, end: Point): Double {
        val deltaX = end.x - start.x
        val deltaY = end.y - start.y
        val lengthSquared = deltaX * deltaX + deltaY * deltaY
        if (lengthSquared == 0.0) return hypot(point.x - start.x, point.y - start.y)
        val share = (((point.x - start.x) * deltaX + (point.y - start.y) * deltaY) / lengthSquared).coerceIn(0.0, 1.0)
        return hypot(point.x - (start.x + share * deltaX), point.y - (start.y + share * deltaY))
    }

    fun touches(element: Element, point: Point, reach: Double): Boolean {
        val points = element.points ?: return false
        val margin = reach + (element.width ?: 0.0) / 2.0
        if (points.size == 1) return hypot(point.x - points[0].x, point.y - points[0].y) <= margin
        for (index in 0 until points.size - 1) {
            if (distanceToSegment(point, points[index], points[index + 1]) <= margin) return true
        }
        return false
    }
}
