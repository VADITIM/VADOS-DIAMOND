package com.vaditim.notes.vault

enum class NoteKind(val extension: String) {
    TEXT("md"),
    CANVAS("vnote");

    companion object {
        fun ofFileName(fileName: String): NoteKind? = entries.firstOrNull { fileName.endsWith("." + it.extension, ignoreCase = true) }
    }
}

sealed interface VaultEntry {
    val path: VaultPath
    val name: String
    val modified: Long

    data class Folder(override val path: VaultPath, override val name: String, override val modified: Long, val record: FolderRecord?) : VaultEntry

    data class Note(override val path: VaultPath, override val name: String, override val modified: Long, val kind: NoteKind) : VaultEntry

    data class Attachment(override val path: VaultPath, override val name: String, override val modified: Long, val size: Long) : VaultEntry
}

data class VaultNode(val entry: VaultEntry, val children: List<VaultNode>)

@JvmInline
value class VaultPath(val value: String) {
    val segments: List<String> get() = if (value.isEmpty()) emptyList() else value.split('/')

    val isRoot: Boolean get() = value.isEmpty()

    val fileName: String get() = segments.lastOrNull() ?: ""

    val parent: VaultPath get() = VaultPath(segments.dropLast(1).joinToString("/"))

    val depth: Int get() = segments.size

    fun child(name: String): VaultPath = VaultPath(if (value.isEmpty()) name else "$value/$name")

    fun isInside(folder: VaultPath): Boolean = folder.isRoot || value == folder.value || value.startsWith(folder.value + "/")

    override fun toString(): String = value

    companion object {
        val ROOT = VaultPath("")
    }
}
