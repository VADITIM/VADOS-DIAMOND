package com.vaditim.notes.vault

import java.time.Instant

object Merge {
    fun element(first: Element, second: Element): Element {
        if (first.deleted != second.deleted) return if (first.deleted) first else second
        return if (isNewer(first.updated, first.device, second.updated, second.device)) first else second
    }

    fun page(first: Page, second: Page): Page {
        val byId = LinkedHashMap<String, Element>()
        first.elements.forEach { byId[it.id] = it }
        second.elements.forEach { incoming -> byId[incoming.id] = byId[incoming.id]?.let { element(it, incoming) } ?: incoming }
        return Page(header(first.header, second.header), byId.values.sortedWith(Element.DRAWING_ORDER))
    }

    fun header(first: PageHeader, second: PageHeader): PageHeader {
        val newer = if (isNewer(first.updated, first.device, second.updated, second.device)) first else second
        return newer.copy(
            deleted = first.deleted || second.deleted,
            extent = extent(first, second),
            extentUpdated = listOfNotNull(first.extentUpdated, second.extentUpdated).maxOrNull(),
        )
    }

    fun group(first: GroupRecord, second: GroupRecord): GroupRecord {
        if (first.deleted != second.deleted) return if (first.deleted) first else second
        return if (isNewer(first.updated, first.device, second.updated, second.device)) first else second
    }

    private fun extent(first: PageHeader, second: PageHeader): Extent {
        val firstDate = first.extentUpdated
        val secondDate = second.extentUpdated
        return when {
            firstDate != null && secondDate != null && firstDate.compareTo(secondDate) != 0 -> if (firstDate > secondDate) first.extent else second.extent
            firstDate != null && secondDate == null -> first.extent
            firstDate == null && secondDate != null -> second.extent
            else -> first.extent.union(second.extent)
        }
    }

    private fun isNewer(firstDate: Instant, firstDevice: String, secondDate: Instant, secondDevice: String): Boolean {
        val byDate = firstDate.compareTo(secondDate)
        return if (byDate != 0) byDate > 0 else firstDevice >= secondDevice
    }
}
