package com.vaditim.notes.vault

import java.time.Instant

object Fixtures {
    private val base: Instant = Instant.parse("2026-10-25T13:00:00Z")

    fun time(seconds: Number): Instant = base.plusMillis((seconds.toDouble() * 1000).toLong())

    fun stroke(id: String, at: Number = 1, tool: Tool = Tool.PEN, order: Int = 0, device: String = "ipad-01", deleted: Boolean = false): Element =
        Element.stroke(id, tool, "#1A1A1A", 0.5, listOf(Point(10.0, 20.0), Point(10.5, 21.25), Point(12.0, 23.0)), order, time(at), device).copy(deleted = deleted)

    fun text(id: String, content: String, at: Number = 1, device: String = "pc-01"): Element =
        Element.text(id, content, TextBox(20.0, 30.0, 80.0), 4.2, "#1A1A1A", 0, time(at), device)

    fun page(elements: List<Element> = emptyList(), extent: Extent = Extent.SINGLE, at: Number = 0, schemaVersion: Int = Page.VAULT_SCHEMA_VERSION): Page =
        Page(
            PageHeader(
                schemaVersion = schemaVersion,
                id = "p_01TEST",
                notebook = if (schemaVersion == Page.NOTEBOOK_SCHEMA_VERSION) "nb_01TEST" else null,
                updated = time(at),
                device = "ipad-01",
                extent = extent,
            ),
            elements,
        )
}
