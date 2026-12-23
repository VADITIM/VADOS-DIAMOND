package com.vaditim.notes.vault

class SyncChanges {
    val added = mutableListOf<String>()
    val updated = mutableListOf<String>()

    val paths: Set<String> get() = (added + updated).toSet()

    fun summary(): String? {
        val shownAdded = added.filter(::isShown)
        val shownUpdated = updated.filter(::isShown)
        return when {
            shownAdded.isEmpty() && shownUpdated.isEmpty() -> null
            shownAdded.size + shownUpdated.size == 1 -> if (shownAdded.isEmpty()) nameOf(shownUpdated.single()) + " updated" else nameOf(shownAdded.single()) + " added"
            else -> listOfNotNull(
                shownAdded.size.takeIf { it > 0 }?.let { "$it new" },
                shownUpdated.size.takeIf { it > 0 }?.let { "$it updated" },
            ).joinToString(" · ")
        }
    }

    private fun isShown(path: String): Boolean = path.split('/').none { it.startsWith('.') }

    private fun nameOf(path: String): String {
        val fileName = path.substringAfterLast('/')
        val kind = NoteKind.ofFileName(fileName) ?: return fileName
        return fileName.dropLast(kind.extension.length + 1)
    }
}
