package com.vaditim.notes.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PageCodecTest {
    @Test
    fun pageRoundTripsToTheSameBytes() {
        val page = Fixtures.page(
            listOf(
                Fixtures.stroke("e_A", at = 1.234),
                Fixtures.stroke("e_B", at = 2, tool = Tool.MARKER),
                Fixtures.text("e_T", "Typed \"quoted\" text / with slash\nand a new line", at = 3),
                Fixtures.stroke("e_GONE", at = 4, deleted = true),
            ),
            Extent(2, 1),
            at = 4,
        )
        val text = PageCodec.encodePage(page)
        val decoded = PageCodec.decodePage(text)
        assertEquals(page.elements.sortedWith(Element.DRAWING_ORDER), decoded.elements)
        assertEquals(text, PageCodec.encodePage(decoded))
    }

    @Test
    fun vaultPagesLeaveOutTheNotebook() {
        val text = PageCodec.encodePage(Fixtures.page())
        assertFalse(text.contains("notebook"))
        assertTrue(text.contains("\"schema_version\": 2"))
        assertNull(PageCodec.decodePage(text).header.notebook)
    }

    @Test
    fun notebookPagesKeepTheirLayout() {
        val page = Fixtures.page(listOf(Fixtures.stroke("e_A")), schemaVersion = Page.NOTEBOOK_SCHEMA_VERSION)
            .let { it.copy(header = it.header.copy(title = "Lecture \"one\"", color = "#FF6B6B", icon = "star", order = 3)) }
        val text = PageCodec.encodePage(page)
        assertTrue(text.startsWith("{\n  \"color\": \"#FF6B6B\",\n  \"deleted\""))
        assertTrue(text.contains("\"notebook\": \"nb_01TEST\",\n  \"order\": 3,\n  \"schema_version\""))
        assertEquals(page, PageCodec.decodePage(text))
    }

    @Test
    fun elementsAreWrittenOnePerLineWithSortedKeys() {
        val text = PageCodec.encodePage(Fixtures.page(listOf(Fixtures.stroke("e_A"))))
        val line = text.lines().single { it.startsWith("    {") }
        assertEquals(
            "    {\"color\":\"#1A1A1A\",\"deleted\":false,\"device\":\"ipad-01\",\"id\":\"e_A\",\"layer\":\"ink\",\"order\":0,\"points\":[[10,20],[10.5,21.25],[12,23]],\"tool\":\"pen\",\"type\":\"stroke\",\"updated\":\"2026-10-25T13:00:01.000Z\",\"width\":0.5}",
            line,
        )
        assertTrue(text.contains("\"extent\": {\"cols\":1,\"rows\":1}"))
    }

    @Test
    fun specExampleWithWholeSecondTimestampsDecodes() {
        val json = """
            {
              "schema_version": 1,
              "id": "p_01HSPEC",
              "notebook": "nb_01HSPEC",
              "updated": "2026-10-25T13:45:00Z",
              "device": "ipad-01",
              "deleted": false,
              "extent": { "cols": 2, "rows": 1 },
              "elements": [
                {
                  "id": "e_01HSPEC", "type": "stroke", "layer": "ink", "order": 12, "tool": "pen", "color": "#1A1A1A", "width": 1.2,
                  "points": [[120.5, 300.2], [121.0, 300.4], [121.8, 300.9]],
                  "updated": "2026-10-25T13:44:10Z", "device": "ipad-01", "deleted": false
                }
              ]
            }
        """.trimIndent()
        val page = PageCodec.decodePage(json)
        assertEquals(Extent(2, 1), page.header.extent)
        assertEquals(Point(121.0, 300.4), page.elements.single().points!![1])
        assertTrue(PageCodec.encodePage(page).contains("[121,300.4]"))
    }

    @Test
    fun shapesAndImportsRoundTrip() {
        val shape = ShapeGeometry(ShapeOutline.POLYGON, "triangle", listOf(Point(0.0, 0.0), Point(10.0, 0.0), Point(5.0, 8.5)), radii = listOf(0.0, 1.5, 0.0))
        val stroke = Fixtures.stroke("e_S").copy(shape = shape)
        val import = Element(id = "e_PDF", type = ElementType.IMPORT_PAGE, layer = Layer.IMPORT, order = 0, asset = "sha256:abc", sourcePage = 0, sourceSizeMillimetres = listOf(215.9, 279.4), placement = Placement(0.0, 0.0, 1.0), fit = Fit.FIT_CELL, inverted = true, updated = Fixtures.time(1), device = "ipad-01")
        val text = PageCodec.encodePage(Fixtures.page(listOf(stroke, import)))
        assertEquals(text, PageCodec.encodePage(PageCodec.decodePage(text)))
        assertTrue(text.contains("\"source_size_mm\":[215.9,279.4]"))
    }

    @Test
    fun unknownSchemaVersionIsRefused() {
        try {
            PageCodec.decodePage("""{"schema_version": 3, "id": "p_01X"}""")
            fail()
        } catch (exception: CodecException.UnsupportedSchemaVersion) {
            assertEquals(3, exception.version)
        }
    }

    @Test(expected = CodecException.Malformed::class)
    fun malformedJsonIsRefused() {
        PageCodec.decodePage("{ not json")
    }

    @Test(expected = CodecException.Invalid::class)
    fun duplicateElementIdsAreInvalid() {
        PageCodec.decodePage(PageCodec.encodePage(Fixtures.page(listOf(Fixtures.stroke("e_A"), Fixtures.stroke("e_A", order = 1)))))
    }

    @Test
    fun numbersAndStringsMatchTheSwiftEncoder() {
        assertEquals("1", CanonicalJson.number(1.0))
        assertEquals("-0.25", CanonicalJson.number(-0.25))
        assertEquals("0.00001", CanonicalJson.number(0.00001))
        assertEquals("\"a/b \\\"c\\\" \\n \\u0001 é\"", CanonicalJson.string("a/b \"c\" \n \u0001 é"))
    }

    @Test
    fun groupsAreWrittenPrettyWithSortedKeys() {
        val group = GroupRecord(id = "g_01A", parent = "Lectures", title = "Week 1", kind = GroupKind.NOTES, updated = Fixtures.time(1), device = "android-01")
        val text = PageCodec.encodeGroup(group)
        assertTrue(text.startsWith("{\n  \"deleted\" : false,\n  \"device\" : \"android-01\""))
        assertEquals(group, PageCodec.decodeGroup(text))
    }
}
