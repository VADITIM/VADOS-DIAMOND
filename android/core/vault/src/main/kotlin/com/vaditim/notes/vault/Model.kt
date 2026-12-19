package com.vaditim.notes.vault

import java.time.Instant

enum class Layer(val key: String, val rank: Int) {
    IMPORT("import", 1),
    MARKER("marker", 2),
    INK("ink", 3),
    TEXT("text", 4),
    OVERLAY("overlay", 5);

    companion object {
        fun of(key: String): Layer = entries.firstOrNull { it.key == key } ?: throw CodecException.Malformed("layer $key")
    }
}

enum class ElementType(val key: String) {
    STROKE("stroke"),
    TEXT("text"),
    IMPORT_PAGE("import");

    companion object {
        fun of(key: String): ElementType = entries.firstOrNull { it.key == key } ?: throw CodecException.Malformed("type $key")
    }
}

enum class Tool(val key: String) {
    PEN("pen"),
    PENCIL("pencil"),
    MARKER("marker");

    val layer: Layer get() = if (this == MARKER) Layer.MARKER else Layer.INK

    companion object {
        fun of(key: String): Tool = entries.firstOrNull { it.key == key } ?: throw CodecException.Malformed("tool $key")
    }
}

data class Point(val x: Double, val y: Double)

data class Extent(val columns: Int, val rows: Int) {
    val cellCount: Int get() = columns * rows

    fun addingColumn(): Extent = Extent(columns + 1, rows)

    fun addingRow(): Extent = Extent(columns, rows + 1)

    fun union(other: Extent): Extent = Extent(maxOf(columns, other.columns), maxOf(rows, other.rows))

    companion object {
        val SINGLE = Extent(1, 1)
    }
}

data class TextBox(val x: Double, val y: Double, val width: Double)

data class Placement(val x: Double, val y: Double, val scale: Double)

enum class Fit(val key: String) {
    ORIGINAL("original"),
    FIT_CELL("fit_cell"),
    FIT_WIDTH("fit_width");

    companion object {
        fun of(key: String): Fit = entries.firstOrNull { it.key == key } ?: throw CodecException.Malformed("fit $key")
    }
}

enum class ShapeOutline(val key: String) {
    POLYGON("polygon"),
    CURVE("curve");

    companion object {
        fun of(key: String): ShapeOutline = entries.firstOrNull { it.key == key } ?: throw CodecException.Malformed("outline $key")
    }
}

data class ShapeGeometry(
    val outline: ShapeOutline,
    val name: String,
    val anchors: List<Point>,
    val handles: List<Point>? = null,
    val radii: List<Double>? = null,
)

data class Element(
    val id: String,
    val type: ElementType,
    val layer: Layer,
    val order: Int,
    val tool: Tool? = null,
    val color: String? = null,
    val width: Double? = null,
    val points: List<Point>? = null,
    val content: String? = null,
    val box: TextBox? = null,
    val fontSize: Double? = null,
    val asset: String? = null,
    val sourcePage: Int? = null,
    val sourceName: String? = null,
    val sourceSizeMillimetres: List<Double>? = null,
    val placement: Placement? = null,
    val fit: Fit? = null,
    val inverted: Boolean? = null,
    val shape: ShapeGeometry? = null,
    val updated: Instant,
    val device: String,
    val deleted: Boolean = false,
) {
    fun tombstone(at: Instant, device: String): Element = copy(deleted = true, updated = at, device = device)

    companion object {
        val DRAWING_ORDER: Comparator<Element> = compareBy<Element>({ it.layer.rank }, { it.order }, { it.id })

        fun stroke(id: String, tool: Tool, color: String, width: Double, points: List<Point>, order: Int, updated: Instant, device: String): Element =
            Element(id = id, type = ElementType.STROKE, layer = tool.layer, order = order, tool = tool, color = color, width = width, points = points, updated = updated, device = device)

        fun text(id: String, content: String, box: TextBox, fontSize: Double, color: String, order: Int, updated: Instant, device: String): Element =
            Element(id = id, type = ElementType.TEXT, layer = Layer.TEXT, order = order, color = color, content = content, box = box, fontSize = fontSize, updated = updated, device = device)
    }
}

data class PageHeader(
    val schemaVersion: Int,
    val id: String,
    val notebook: String?,
    val updated: Instant,
    val device: String,
    val deleted: Boolean = false,
    val extent: Extent = Extent.SINGLE,
    val extentUpdated: Instant? = null,
    val title: String? = null,
    val color: String? = null,
    val icon: String? = null,
    val order: Int? = null,
    val group: String? = null,
)

data class Page(val header: PageHeader, val elements: List<Element> = emptyList()) {
    val id: String get() = header.id

    val liveElements: List<Element> get() = elements.filter { !it.deleted }.sortedWith(Element.DRAWING_ORDER)

    fun element(id: String): Element? = elements.firstOrNull { it.id == id }

    fun nextOrder(layer: Layer): Int = (elements.filter { it.layer == layer }.maxOfOrNull { it.order } ?: -1) + 1

    fun replacing(element: Element): Page {
        val index = elements.indexOfFirst { it.id == element.id }
        val updated = if (index < 0) elements + element else elements.toMutableList().also { it[index] = element }
        return copy(elements = updated)
    }

    companion object {
        const val NOTEBOOK_SCHEMA_VERSION = 1
        const val VAULT_SCHEMA_VERSION = 2

        fun blank(id: String, updated: Instant, device: String): Page =
            Page(PageHeader(schemaVersion = VAULT_SCHEMA_VERSION, id = id, notebook = null, updated = updated, device = device))
    }
}

enum class GroupKind(val key: String) {
    FOLDERS("folders"),
    NOTES("notes");

    companion object {
        fun of(key: String): GroupKind = entries.firstOrNull { it.key == key } ?: throw CodecException.Malformed("kind $key")
    }
}

data class GroupRecord(
    val id: String,
    val parent: String?,
    val title: String,
    val kind: GroupKind,
    val order: Int? = null,
    val updated: Instant,
    val device: String,
    val deleted: Boolean = false,
    val schemaVersion: Int = 1,
)

data class FolderRecord(
    val color: String? = null,
    val icon: String? = null,
    val order: Int? = null,
    val group: String? = null,
    val updated: Instant,
    val device: String,
)
