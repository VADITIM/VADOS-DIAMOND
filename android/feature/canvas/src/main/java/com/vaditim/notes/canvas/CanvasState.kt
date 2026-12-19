package com.vaditim.notes.canvas

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.vaditim.notes.vault.Element
import com.vaditim.notes.vault.Extent
import com.vaditim.notes.vault.Identifier
import com.vaditim.notes.vault.Page
import com.vaditim.notes.vault.Point
import com.vaditim.notes.vault.StrokeGeometry
import com.vaditim.notes.vault.Timestamp
import com.vaditim.notes.vault.Tool
import java.time.Instant

data class CanvasEdit(val added: List<Element>, val erased: List<Element>)

@Stable
class CanvasState(initial: Page, private val device: String) {
    var page by mutableStateOf(initial)
        private set
    var revision by mutableIntStateOf(0)
        private set
    var tool by mutableStateOf(CanvasTool.PEN)
    val colors = mutableStateMapOf(Tool.PEN to InkTools.colors(Tool.PEN).first(), Tool.MARKER to InkTools.colors(Tool.MARKER).first())
    val live = mutableStateListOf<Point>()
    var hasSeenStylus by mutableStateOf(false)
    var scale by mutableFloatStateOf(0f)
    var offset by mutableStateOf(Offset.Zero)
    private val undoStack = ArrayDeque<CanvasEdit>()
    private val redoStack = ArrayDeque<CanvasEdit>()
    private val erasing = mutableListOf<Element>()

    val canUndo: Boolean get() = revision >= 0 && undoStack.isNotEmpty()
    val canRedo: Boolean get() = revision >= 0 && redoStack.isNotEmpty()

    fun fit(width: Float, height: Float, margin: Float) {
        val extent = page.header.extent
        val pageWidth = extent.columns * PaperStyle.cellWidth
        val pageHeight = extent.rows * PaperStyle.cellHeight
        scale = minOf((width - margin * 2) / pageWidth, (height - margin * 2) / pageHeight)
        offset = Offset((width - pageWidth * scale) / 2f, (height - pageHeight * scale) / 2f)
    }

    fun toPage(screen: Offset): Point = Point(((screen.x - offset.x) / scale).toDouble(), ((screen.y - offset.y) / scale).toDouble())

    fun transform(centroid: Offset, pan: Offset, zoom: Float, minimum: Float, maximum: Float) {
        val next = (scale * zoom).coerceIn(minimum, maximum)
        val applied = next / scale
        offset = (offset - centroid) * applied + centroid + pan
        scale = next
    }

    fun begin(point: Point) {
        live.clear()
        live += point
        erasing.clear()
        if (tool == CanvasTool.ERASER) erase(point)
    }

    fun extend(point: Point) {
        if (tool == CanvasTool.ERASER) {
            erase(point)
            return
        }
        live += point
    }

    fun cancel() {
        live.clear()
        if (erasing.isNotEmpty()) {
            erasing.forEach { gone -> page = page.replacing(gone) }
            erasing.clear()
            touched()
        }
    }

    fun commit() {
        val ink = tool.ink
        if (ink != null && live.isNotEmpty()) {
            val now = Timestamp.now()
            val points = StrokeGeometry.thinned(live.toList())
            val element = Element.stroke(Identifier.make(Identifier.ELEMENT_PREFIX, now), ink, colors.getValue(ink), InkTools.width(ink), points, page.nextOrder(ink.layer), now, device)
            page = page.replacing(element).withUpdated(now)
            record(CanvasEdit(added = listOf(element), erased = emptyList()))
        }
        if (erasing.isNotEmpty()) {
            record(CanvasEdit(added = emptyList(), erased = erasing.toList()))
            erasing.clear()
        }
        live.clear()
        touched()
    }

    fun undo() {
        val edit = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(apply(edit))
        touched()
    }

    fun redo() {
        val edit = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(apply(edit))
        touched()
    }

    fun addColumn() = resize(page.header.extent.addingColumn())

    fun addRow() = resize(page.header.extent.addingRow())

    private fun resize(extent: Extent) {
        val now = Timestamp.now()
        page = page.copy(header = page.header.copy(extent = extent, extentUpdated = now, updated = now, device = device))
        touched()
    }

    private fun erase(point: Point) {
        val reach = InkTools.eraserRadius
        val now = Timestamp.now()
        val hits = page.elements.filter { !it.deleted && it.points != null && StrokeGeometry.touches(it, point, reach) }
        for (hit in hits) {
            erasing += hit
            page = page.replacing(hit.tombstone(now, device))
        }
        if (hits.isNotEmpty()) {
            page = page.withUpdated(now)
            touched()
        }
    }

    private fun apply(edit: CanvasEdit): CanvasEdit {
        val now = Timestamp.now()
        var updated = page
        val removed = edit.added.mapNotNull { added -> updated.element(added.id)?.takeIf { !it.deleted } }
        removed.forEach { updated = updated.replacing(it.tombstone(now, device)) }
        val recreated = edit.erased.map { gone ->
            gone.copy(id = Identifier.make(Identifier.ELEMENT_PREFIX, now), updated = now, device = device, deleted = false)
        }
        recreated.forEach { updated = updated.replacing(it) }
        page = updated.withUpdated(now)
        return CanvasEdit(added = recreated, erased = removed)
    }

    private fun record(edit: CanvasEdit) {
        undoStack.addLast(edit)
        if (undoStack.size > UNDO_LIMIT) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun touched() {
        revision++
    }

    private fun Page.withUpdated(now: Instant): Page = copy(header = header.copy(updated = now, device = device))

    companion object {
        const val UNDO_LIMIT = 200
    }
}
