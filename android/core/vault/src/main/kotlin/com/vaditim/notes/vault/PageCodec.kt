package com.vaditim.notes.vault

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

object PageCodec {
    private val supportedPageVersions = setOf(Page.NOTEBOOK_SCHEMA_VERSION, Page.VAULT_SCHEMA_VERSION)

    fun decodePage(text: String): Page {
        val root = parseObject(text)
        val version = root.requiredInt("schema_version")
        if (version !in supportedPageVersions) throw CodecException.UnsupportedSchemaVersion(version)
        val header = PageHeader(
            schemaVersion = version,
            id = root.requiredString("id"),
            notebook = if (version == Page.NOTEBOOK_SCHEMA_VERSION) root.requiredString("notebook") else root.optionalString("notebook"),
            updated = root.requiredInstant("updated"),
            device = root.requiredString("device"),
            deleted = root.requiredBoolean("deleted"),
            extent = decodeExtent(root.requiredObject("extent")),
            extentUpdated = root.optionalInstant("extent_updated"),
            title = root.optionalString("title"),
            color = root.optionalString("color"),
            icon = root.optionalString("icon"),
            order = root.optionalInt("order"),
            group = root.optionalString("group"),
        )
        val elements = (root["elements"] ?: throw CodecException.Malformed("missing elements")).asArray("elements").map { decodeElement(it.asObject("element")) }
        val page = Page(header, elements.sortedWith(Element.DRAWING_ORDER))
        validate(page)
        return page
    }

    fun encodePage(page: Page): String {
        val header = page.header
        val lines = mutableListOf("{")
        header.color?.let { lines += "  \"color\": ${CanonicalJson.string(it)}," }
        lines += "  \"deleted\": ${header.deleted},"
        lines += "  \"device\": ${CanonicalJson.string(header.device)},"
        lines += "  \"extent\": ${CanonicalJson.compact(encodeExtent(header.extent))},"
        header.extentUpdated?.let { lines += "  \"extent_updated\": ${CanonicalJson.string(Timestamp.format(it))}," }
        header.group?.let { lines += "  \"group\": ${CanonicalJson.string(it)}," }
        header.icon?.let { lines += "  \"icon\": ${CanonicalJson.string(it)}," }
        lines += "  \"id\": ${CanonicalJson.string(header.id)},"
        header.notebook?.let { lines += "  \"notebook\": ${CanonicalJson.string(it)}," }
        header.order?.let { lines += "  \"order\": $it," }
        lines += "  \"schema_version\": ${header.schemaVersion},"
        header.title?.let { lines += "  \"title\": ${CanonicalJson.string(it)}," }
        lines += "  \"updated\": ${CanonicalJson.string(Timestamp.format(header.updated))},"
        val elements = page.elements.sortedWith(Element.DRAWING_ORDER)
        if (elements.isEmpty()) {
            lines += "  \"elements\": []"
        } else {
            lines += "  \"elements\": ["
            lines += elements.joinToString(",\n") { "    " + CanonicalJson.compact(encodeElement(it)) }
            lines += "  ]"
        }
        lines += "}"
        return lines.joinToString("\n") + "\n"
    }

    fun validate(page: Page) {
        if (!Identifier.hasPrefix(Identifier.PAGE_PREFIX, page.id)) throw CodecException.Invalid("page id ${page.id}")
        if (page.header.extent.columns < 1 || page.header.extent.rows < 1) throw CodecException.Invalid("extent ${page.header.extent}")
        val seen = HashSet<String>()
        for (element in page.elements) {
            if (!seen.add(element.id)) throw CodecException.Invalid("duplicate element id ${element.id}")
            when (element.type) {
                ElementType.STROKE -> {
                    if (element.layer != Layer.INK && element.layer != Layer.MARKER) throw CodecException.Invalid("stroke ${element.id} on layer ${element.layer.key}")
                    if (!element.deleted && element.points.isNullOrEmpty()) throw CodecException.Invalid("stroke ${element.id} has no points")
                }
                ElementType.TEXT -> if (element.layer != Layer.TEXT) throw CodecException.Invalid("text ${element.id} on layer ${element.layer.key}")
                ElementType.IMPORT_PAGE -> if (element.layer != Layer.IMPORT) throw CodecException.Invalid("import ${element.id} on layer ${element.layer.key}")
            }
        }
    }

    fun decodeGroup(text: String): GroupRecord {
        val root = parseObject(text)
        val version = root.requiredInt("schema_version")
        if (version != 1) throw CodecException.UnsupportedSchemaVersion(version)
        val group = GroupRecord(
            id = root.requiredString("id"),
            parent = root.optionalString("parent"),
            title = root.requiredString("title"),
            kind = GroupKind.of(root.requiredString("kind")),
            order = root.optionalInt("order"),
            updated = root.requiredInstant("updated"),
            device = root.requiredString("device"),
            deleted = root.requiredBoolean("deleted"),
            schemaVersion = version,
        )
        if (!Identifier.hasPrefix(Identifier.GROUP_PREFIX, group.id)) throw CodecException.Invalid("group id ${group.id}")
        return group
    }

    fun encodeGroup(group: GroupRecord): String {
        val fields = linkedMapOf<String, JsonElement>(
            "schema_version" to JsonPrimitive(group.schemaVersion),
            "id" to JsonPrimitive(group.id),
            "title" to JsonPrimitive(group.title),
            "kind" to JsonPrimitive(group.kind.key),
            "updated" to JsonPrimitive(Timestamp.format(group.updated)),
            "device" to JsonPrimitive(group.device),
            "deleted" to JsonPrimitive(group.deleted),
        )
        group.parent?.let { fields["parent"] = JsonPrimitive(it) }
        group.order?.let { fields["order"] = JsonPrimitive(it) }
        return CanonicalJson.pretty(JsonObject(fields)) + "\n"
    }

    fun decodeFolder(text: String): FolderRecord {
        val root = parseObject(text)
        return FolderRecord(
            color = root.optionalString("color"),
            icon = root.optionalString("icon"),
            order = root.optionalInt("order"),
            group = root.optionalString("group"),
            updated = root.requiredInstant("updated"),
            device = root.requiredString("device"),
        )
    }

    fun encodeFolder(folder: FolderRecord): String {
        val fields = linkedMapOf<String, JsonElement>(
            "updated" to JsonPrimitive(Timestamp.format(folder.updated)),
            "device" to JsonPrimitive(folder.device),
        )
        folder.color?.let { fields["color"] = JsonPrimitive(it) }
        folder.icon?.let { fields["icon"] = JsonPrimitive(it) }
        folder.order?.let { fields["order"] = JsonPrimitive(it) }
        folder.group?.let { fields["group"] = JsonPrimitive(it) }
        return CanonicalJson.pretty(JsonObject(fields)) + "\n"
    }

    private fun decodeElement(fields: JsonObject): Element = Element(
        id = fields.requiredString("id"),
        type = ElementType.of(fields.requiredString("type")),
        layer = Layer.of(fields.requiredString("layer")),
        order = fields.requiredInt("order"),
        tool = fields.optionalString("tool")?.let(Tool::of),
        color = fields.optionalString("color"),
        width = fields.optionalDouble("width"),
        points = fields["points"]?.takeUnless { it is JsonNull }?.asArray("points")?.map(::decodePoint),
        content = fields.optionalString("content"),
        box = fields["box"]?.takeUnless { it is JsonNull }?.asObject("box")?.let { TextBox(it.requiredDouble("x"), it.requiredDouble("y"), it.requiredDouble("width")) },
        fontSize = fields.optionalDouble("font_size"),
        asset = fields.optionalString("asset"),
        sourcePage = fields.optionalInt("source_page"),
        sourceName = fields.optionalString("source_name"),
        sourceSizeMillimetres = fields["source_size_mm"]?.takeUnless { it is JsonNull }?.asArray("source_size_mm")?.map { it.asDouble("source_size_mm") },
        placement = fields["placement"]?.takeUnless { it is JsonNull }?.asObject("placement")?.let { Placement(it.requiredDouble("x"), it.requiredDouble("y"), it.requiredDouble("scale")) },
        fit = fields.optionalString("fit")?.let(Fit::of),
        inverted = fields.optionalBoolean("inverted"),
        shape = fields["shape"]?.takeUnless { it is JsonNull }?.asObject("shape")?.let(::decodeShape),
        updated = fields.requiredInstant("updated"),
        device = fields.requiredString("device"),
        deleted = fields.requiredBoolean("deleted"),
    )

    private fun decodeShape(fields: JsonObject): ShapeGeometry = ShapeGeometry(
        outline = ShapeOutline.of(fields.requiredString("outline")),
        name = fields.requiredString("name"),
        anchors = (fields["anchors"] ?: throw CodecException.Malformed("missing anchors")).asArray("anchors").map(::decodePoint),
        handles = fields["handles"]?.takeUnless { it is JsonNull }?.asArray("handles")?.map(::decodePoint),
        radii = fields["radii"]?.takeUnless { it is JsonNull }?.asArray("radii")?.map { it.asDouble("radii") },
    )

    private fun decodePoint(element: JsonElement): Point {
        val pair = element.asArray("point")
        if (pair.size != 2) throw CodecException.Malformed("point of ${pair.size} values")
        return Point(pair[0].asDouble("x"), pair[1].asDouble("y"))
    }

    private fun decodeExtent(fields: JsonObject): Extent = Extent(fields.requiredInt("cols"), fields.requiredInt("rows"))

    private fun encodeExtent(extent: Extent): JsonObject = JsonObject(mapOf("cols" to JsonPrimitive(extent.columns), "rows" to JsonPrimitive(extent.rows)))

    private fun encodeElement(element: Element): JsonObject {
        val fields = linkedMapOf<String, JsonElement>(
            "id" to JsonPrimitive(element.id),
            "type" to JsonPrimitive(element.type.key),
            "layer" to JsonPrimitive(element.layer.key),
            "order" to JsonPrimitive(element.order),
            "updated" to JsonPrimitive(Timestamp.format(element.updated)),
            "device" to JsonPrimitive(element.device),
            "deleted" to JsonPrimitive(element.deleted),
        )
        element.tool?.let { fields["tool"] = JsonPrimitive(it.key) }
        element.color?.let { fields["color"] = JsonPrimitive(it) }
        element.width?.let { fields["width"] = number(it) }
        element.points?.let { points -> fields["points"] = JsonArray(points.map(::encodePoint)) }
        element.content?.let { fields["content"] = JsonPrimitive(it) }
        element.box?.let { fields["box"] = JsonObject(mapOf("x" to number(it.x), "y" to number(it.y), "width" to number(it.width))) }
        element.fontSize?.let { fields["font_size"] = number(it) }
        element.asset?.let { fields["asset"] = JsonPrimitive(it) }
        element.sourcePage?.let { fields["source_page"] = JsonPrimitive(it) }
        element.sourceName?.let { fields["source_name"] = JsonPrimitive(it) }
        element.sourceSizeMillimetres?.let { sizes -> fields["source_size_mm"] = JsonArray(sizes.map(::number)) }
        element.placement?.let { fields["placement"] = JsonObject(mapOf("x" to number(it.x), "y" to number(it.y), "scale" to number(it.scale))) }
        element.fit?.let { fields["fit"] = JsonPrimitive(it.key) }
        element.inverted?.let { fields["inverted"] = JsonPrimitive(it) }
        element.shape?.let { fields["shape"] = encodeShape(it) }
        return JsonObject(fields)
    }

    private fun encodeShape(shape: ShapeGeometry): JsonObject {
        val fields = linkedMapOf<String, JsonElement>(
            "outline" to JsonPrimitive(shape.outline.key),
            "name" to JsonPrimitive(shape.name),
            "anchors" to JsonArray(shape.anchors.map(::encodePoint)),
        )
        shape.handles?.let { handles -> fields["handles"] = JsonArray(handles.map(::encodePoint)) }
        shape.radii?.let { radii -> fields["radii"] = JsonArray(radii.map(::number)) }
        return JsonObject(fields)
    }

    private fun encodePoint(point: Point): JsonArray = JsonArray(listOf(number(point.x), number(point.y)))

    @OptIn(ExperimentalSerializationApi::class)
    private fun number(value: Double): JsonPrimitive = JsonUnquotedLiteral(CanonicalJson.number(value))

    private fun parseObject(text: String): JsonObject = try {
        Json.parseToJsonElement(text).jsonObject
    } catch (exception: Exception) {
        throw CodecException.Malformed(exception.message ?: "not a JSON object")
    }

    private fun JsonElement.asObject(name: String): JsonObject = this as? JsonObject ?: throw CodecException.Malformed("$name is not an object")

    private fun JsonElement.asArray(name: String): JsonArray = this as? JsonArray ?: throw CodecException.Malformed("$name is not an array")

    private fun JsonElement.asDouble(name: String): Double = (this as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull ?: throw CodecException.Malformed("$name is not a number")

    private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive

    private fun JsonObject.optionalString(key: String): String? = primitive(key)?.let { if (it.isString) it.content else throw CodecException.Malformed("$key is not a string") }

    private fun JsonObject.requiredString(key: String): String = optionalString(key) ?: throw CodecException.Malformed("missing $key")

    private fun JsonObject.optionalInt(key: String): Int? = primitive(key)?.let { it.intOrNull ?: throw CodecException.Malformed("$key is not an integer") }

    private fun JsonObject.requiredInt(key: String): Int = optionalInt(key) ?: throw CodecException.Malformed("missing $key")

    private fun JsonObject.optionalDouble(key: String): Double? = this[key]?.takeUnless { it is JsonNull }?.asDouble(key)

    private fun JsonObject.requiredDouble(key: String): Double = optionalDouble(key) ?: throw CodecException.Malformed("missing $key")

    private fun JsonObject.optionalBoolean(key: String): Boolean? = primitive(key)?.let { it.booleanOrNull ?: throw CodecException.Malformed("$key is not a boolean") }

    private fun JsonObject.requiredBoolean(key: String): Boolean = optionalBoolean(key) ?: throw CodecException.Malformed("missing $key")

    private fun JsonObject.optionalInstant(key: String): Instant? = optionalString(key)?.let { Timestamp.parse(it) ?: throw CodecException.Malformed("$key is not a timestamp") }

    private fun JsonObject.requiredInstant(key: String): Instant = optionalInstant(key) ?: throw CodecException.Malformed("missing $key")

    private fun JsonObject.requiredObject(key: String): JsonObject = (this[key] ?: throw CodecException.Malformed("missing $key")).asObject(key)
}
