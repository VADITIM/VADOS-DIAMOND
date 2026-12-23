package com.vaditim.notes.vault

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class MigrationReport(val folders: Int, val notes: Int, val assets: Int, val groups: Int, val skipped: Int)

object NotebookMigration {
    private val dayFormat = DateTimeFormatter.ofPattern("dd-MM-yy").withZone(ZoneOffset.UTC)

    fun migrate(source: File, notesRoot: File, metadataRoot: File): MigrationReport {
        val notebooks = source.resolve("notebooks").listFiles { file -> file.isDirectory }.orEmpty().mapNotNull { directory ->
            val header = directory.resolve("notebook.json").takeIf { it.isFile }?.let { Json.parseToJsonElement(it.readText()).jsonObject } ?: return@mapNotNull null
            Notebook(directory, header)
        }.associateBy { it.id }

        val groups = source.resolve("groups").listFiles { file -> file.extension == "json" }.orEmpty()
            .map { PageCodec.decodeGroup(it.readText()) }
            .filter { !it.deleted }

        val usedNames = mutableMapOf<String, MutableSet<String>>()
        val folderPaths = mutableMapOf<String, File?>()
        var skipped = 0
        var folderCount = 0
        var noteCount = 0

        fun folderOf(notebook: Notebook): File? = folderPaths.getOrPut(notebook.id) {
            if (notebook.deleted) return@getOrPut null
            val parent = notebook.parent?.let { notebooks[it] }
            val parentDirectory = if (notebook.parent == null) notesRoot else parent?.let { folderOf(it) }
            if (parentDirectory == null) return@getOrPut null
            val directory = parentDirectory.resolve(uniqueName(usedNames, parentDirectory, notebook.title, ""))
            directory.mkdirs()
            folderCount++
            writeFolderRecord(directory, notebook)
            directory
        }

        notebooks.values.sortedWith(compareBy({ it.order }, { it.title })).forEach { notebook ->
            val directory = folderOf(notebook)
            if (directory == null) {
                skipped += notebook.directory.resolve("pages").listFiles().orEmpty().size
                return@forEach
            }
            val pages = notebook.directory.resolve("pages").listFiles { file -> file.extension == "json" }.orEmpty()
                .map { PageCodec.decodePage(it.readText()) }
                .sortedWith(compareBy({ it.header.order ?: Int.MAX_VALUE }, { it.header.updated }))
            pages.forEach { page ->
                if (page.header.deleted) {
                    skipped++
                    return@forEach
                }
                val title = page.header.title?.takeIf { FileNames.cleaned(it).isNotEmpty() } ?: dayFormat.format(page.header.updated)
                val file = directory.resolve(uniqueName(usedNames, directory, title, ".vnote"))
                val converted = page.copy(header = page.header.copy(schemaVersion = Page.VAULT_SCHEMA_VERSION, notebook = null, title = null))
                file.writeText(PageCodec.encodePage(converted))
                noteCount++
            }
        }

        val groupDirectory = metadataRoot.resolve(".vados/groups").also { it.mkdirs() }
        groups.forEach { groupDirectory.resolve(it.id + ".json").writeText(PageCodec.encodeGroup(it.copy(parent = null))) }

        val assetDirectory = metadataRoot.resolve(".vados/assets").also { it.mkdirs() }
        val assets = source.resolve("assets").listFiles { file -> file.isFile }.orEmpty()
        assets.forEach { it.copyTo(assetDirectory.resolve(it.name), overwrite = true) }

        return MigrationReport(folderCount, noteCount, assets.size, groups.size, skipped)
    }

    private fun writeFolderRecord(directory: File, notebook: Notebook) {
        val fields = notebook.header
        val record = FolderRecord(
            color = fields.text("color"),
            icon = fields.text("icon"),
            order = fields.text("order")?.toIntOrNull(),
            group = fields.text("group"),
            updated = Timestamp.parse(fields.text("updated") ?: "") ?: Timestamp.now(),
            device = fields.text("device") ?: "migration",
        )
        directory.resolve(".folder.json").writeText(PageCodec.encodeFolder(record))
    }

    private fun uniqueName(used: MutableMap<String, MutableSet<String>>, directory: File, title: String, extension: String): String {
        val base = FileNames.cleaned(title).ifEmpty { "Untitled" }
        val taken = used.getOrPut(directory.path) { mutableSetOf() }
        var candidate = base
        var counter = 2
        while (!taken.add((candidate + extension).lowercase())) candidate = "$base ${counter++}"
        return candidate + extension
    }

    private class Notebook(val directory: File, val header: JsonObject) {
        val id: String = header.text("id") ?: directory.name
        val title: String = header.text("title") ?: id
        val parent: String? = header.text("parent")
        val order: Int = header.text("order")?.toIntOrNull() ?: 0
        val deleted: Boolean = header.text("deleted") == "true"
    }

    private fun JsonObject.text(key: String): String? = this[key]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.content

    @JvmStatic
    fun main(arguments: Array<String>) {
        val report = migrate(File(arguments[0]), File(arguments[1]), File(arguments[2]))
        println(report)
    }
}
