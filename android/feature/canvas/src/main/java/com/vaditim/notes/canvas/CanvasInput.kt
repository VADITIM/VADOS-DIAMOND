package com.vaditim.notes.canvas

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType

private enum class GestureMode { DRAW, TRANSFORM }

suspend fun PointerInputScope.canvasGestures(state: CanvasState, minimumScale: () -> Float, maximumScale: () -> Float, tapMilliseconds: Long, tapSlop: Float, isReading: () -> Boolean) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val isStylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
        if (isStylus) state.hasSeenStylus = true
        val isReadOnly = isReading()
        var mode = if (!isReadOnly && (isStylus || !state.hasSeenStylus)) GestureMode.DRAW else GestureMode.TRANSFORM
        val drawingPointer = down.id
        val startTime = down.uptimeMillis
        var mostPointers = 1
        var travel = 0f
        if (mode == GestureMode.DRAW) state.begin(state.toPage(down.position))
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            mostPointers = maxOf(mostPointers, pressed.size)
            if (mode == GestureMode.DRAW && !isStylus && pressed.size >= 2) {
                state.cancel()
                mode = GestureMode.TRANSFORM
            }
            when (mode) {
                GestureMode.DRAW -> {
                    val change = event.changes.firstOrNull { it.id == drawingPointer && it.pressed } ?: continue
                    change.historical.forEach { state.extend(state.toPage(it.position)) }
                    state.extend(state.toPage(change.position))
                    change.consume()
                }
                GestureMode.TRANSFORM -> {
                    val pan = event.calculatePan()
                    val zoom = event.calculateZoom()
                    val centroid = event.calculateCentroid(useCurrent = true)
                    travel += pan.getDistance()
                    if (centroid != Offset.Unspecified) state.transform(centroid, pan, zoom, minimumScale(), maximumScale())
                    event.changes.forEach { it.consume() }
                }
            }
        }
        val duration = (currentEvent.changes.firstOrNull()?.uptimeMillis ?: startTime) - startTime
        when (mode) {
            GestureMode.DRAW -> state.commit()
            GestureMode.TRANSFORM -> if (!isReadOnly && duration <= tapMilliseconds && travel <= tapSlop) {
                when (mostPointers) {
                    2 -> state.undo()
                    3 -> state.redo()
                }
            }
        }
    }
}
