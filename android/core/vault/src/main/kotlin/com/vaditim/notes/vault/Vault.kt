package com.vaditim.notes.vault

import java.io.File
import java.io.IOException
import java.time.Instant

class Vault(val root: File, val device: String, private val clock: () -> Instant = Timestamp::now) {
    private val createdRecord = CreatedRecord(File(File(root, APP_DIRECTORY), CREATED_RECORD), ::writeAtomically)

    init {
        root.mkdirs()
    }

    fun file(path: VaultPath): File = if (path.isRoot) root else File(root, path.value)

    fun exists(path: VaultPath): Boolean = file(path).exists()

    fun list(folder: VaultPath = VaultPath.ROOT): List<VaultEntry> {
        val directory = file(folder)
        val children = directory.listFiles() ?: return emptyList()
        val entries = children.filter { !it.name.startsWith('.') }.mapNotNull { entry(folder.child(it.name), it) }
        val folders = entries.filterIsInstance<VaultEntry.Folder>().sortedWith(compareBy<VaultEntry.Folder, Int?>(nullsLast()) { it.record?.order }.thenBy(NaturalOrder) { it.name })
        val notes = entries.filterIsInstance<VaultEntry.Note>().sortedWith(compareBy(NaturalOrder) { it.name })
        val attachments = entries.filterIsInstance<VaultEntry.Attachment>().sortedWith(compareBy(NaturalOrder) { it.name })
        return folders + notes + attachments
    }

    fun tree(folder: VaultPath = VaultPath.ROOT): List<VaultNode> =
        list(folder).map { entry -> VaultNode(entry, if (entry is VaultEntry.Folder) tree(entry.path) else emptyList()) }

    fun entry(path: VaultPath): VaultEntry? = entry(path, file(path))

    fun search(query: String, folder: VaultPath = VaultPath.ROOT): List<VaultEntry> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val found = mutableListOf<VaultEntry>()
        val pending = ArrayDeque(listOf(folder))
        while (pending.isNotEmpty()) {
            for (entry in list(pending.removeFirst())) {
                val isNamed = entry !is VaultEntry.Attachment && entry.name.contains(needle, ignoreCase = true)
                val isWritten = entry is VaultEntry.Note && entry.kind == NoteKind.TEXT && runCatching { readText(entry.path).contains(needle, ignoreCase = true) }.getOrDefault(false)
                if (isNamed || isWritten) found += entry
                if (entry is VaultEntry.Folder) pending.addLast(entry.path)
            }
        }
        return found
    }

    fun createFolder(parent: VaultPath, name: String): VaultPath {
        val path = parent.child(available(parent, FileNames.cleaned(name).ifEmpty { UNTITLED_FOLDER }, ""))
        if (!file(path).mkdirs()) throw IOException("cannot create $path")
        return path
    }

    fun createTextNote(parent: VaultPath, name: String, content: String = ""): VaultPath {
        val path = parent.child(available(parent, FileNames.cleaned(name).ifEmpty { UNTITLED_NOTE }, "." + NoteKind.TEXT.extension))
        writeText(path, content)
        return path
    }

    fun createCanvasNote(parent: VaultPath, name: String): VaultPath {
        val path = parent.child(available(parent, FileNames.cleaned(name).ifEmpty { UNTITLED_NOTE }, "." + NoteKind.CANVAS.extension))
        val now = clock()
        writePage(path, Page.blank(Identifier.make(Identifier.PAGE_PREFIX, now), now, device))
        return path
    }

    fun rename(path: VaultPath, newName: String): VaultPath {
        val source = file(path)
        val extension = (entry(path) as? VaultEntry.Note)?.kind?.extension?.let { ".$it" } ?: ""
        val cleaned = FileNames.cleaned(newName)
        if (cleaned.isEmpty()) return path
        if (cleaned + extension == path.fileName) return path
        if (!source.exists()) throw IOException("missing $path")
        val target = path.parent.child(available(path.parent, cleaned, extension, except = path.fileName))
        if (target.fileName.equals(path.fileName, ignoreCase = true) && target.fileName != path.fileName) {
            val passing = File(source.parentFile, "." + source.name + RENAMING_SUFFIX)
            move(source, passing)
            try {
                move(passing, file(target))
            } catch (exception: IOException) {
                move(passing, source)
                throw exception
            }
            carryCreated(path, target)
            return target
        }
        move(source, file(target))
        carryCreated(path, target)
        return target
    }

    fun move(path: VaultPath, destination: VaultPath): VaultPath {
        if (path.isRoot || destination.isInside(path)) throw IOException("cannot move $path into $destination")
        if (path.parent == destination) return path
        val entry = entry(path) ?: throw IOException("missing $path")
        val extension = (entry as? VaultEntry.Note)?.kind?.extension?.let { ".$it" } ?: ""
        val stem = if (extension.isEmpty()) path.fileName else path.fileName.dropLast(extension.length)
        val target = destination.child(available(destination, stem, extension))
        move(file(path), file(target))
        carryCreated(path, target)
        return target
    }

    fun delete(path: VaultPath): TrashReceipt {
        if (path.isRoot) throw IOException("cannot delete the vault")
        var stamp = clock().toEpochMilli()
        while (File(trashDirectory, stamp.toString()).exists()) stamp++
        val batch = File(trashDirectory, stamp.toString())
        val trashed = File(batch, path.value)
        trashed.parentFile.mkdirs()
        move(file(path), trashed)
        writeAtomically(File(batch, TRASH_RECEIPT), path.value)
        return TrashReceipt(path, trashed)
    }

    fun trashed(since: Long = 0L): List<TrashedEntry> {
        val batches = trashDirectory.listFiles { file -> file.isDirectory } ?: return emptyList()
        return batches.mapNotNull { batch ->
            val deletedAt = batch.name.toLongOrNull() ?: return@mapNotNull null
            if (deletedAt < since) return@mapNotNull null
            val original = File(batch, TRASH_RECEIPT).takeIf { it.isFile }?.readText()?.trim()?.let(::VaultPath) ?: guessOriginal(batch) ?: return@mapNotNull null
            val trashed = File(batch, original.value)
            if (!trashed.exists()) return@mapNotNull null
            TrashedEntry(TrashReceipt(original, trashed), deletedAt, entry(original, trashed))
        }.sortedByDescending { it.deletedAt }
    }

    fun purge(receipt: TrashReceipt) {
        if (!receipt.trashed.canonicalPath.startsWith(trashDirectory.canonicalPath)) throw IOException("not in the trash: ${receipt.trashed}")
        receipt.trashed.deleteRecursively()
        tidyTrash(receipt)
    }

    private fun guessOriginal(batch: File): VaultPath? {
        var current = batch
        val parts = mutableListOf<String>()
        while (true) {
            val children = current.listFiles()?.filter { it.name != TRASH_RECEIPT } ?: return null
            val only = children.singleOrNull() ?: return null
            parts += only.name
            if (!only.isDirectory || (only.listFiles()?.size ?: 0) != 1 || only.listFiles()?.first()?.isDirectory != true) return VaultPath(parts.joinToString("/"))
            current = only
        }
    }

    private fun tidyTrash(receipt: TrashReceipt) {
        var current = receipt.trashed.parentFile
        while (current != null && current.canonicalPath.startsWith(trashDirectory.canonicalPath) && current.canonicalPath != trashDirectory.canonicalPath) {
            val left = current.listFiles()?.filter { it.name != TRASH_RECEIPT } ?: break
            if (left.isNotEmpty()) break
            current.listFiles()?.forEach { it.delete() }
            current.delete()
            current = current.parentFile
        }
    }

    fun restore(receipt: TrashReceipt, into: VaultPath? = null): VaultPath {
        val parent = into ?: receipt.original.parent
        file(parent).mkdirs()
        val entry = entry(receipt.original, receipt.trashed)
        val extension = (entry as? VaultEntry.Note)?.kind?.extension?.let { ".$it" } ?: ""
        val name = receipt.original.fileName
        val stem = if (extension.isEmpty()) name else name.dropLast(extension.length)
        val target = parent.child(available(parent, stem, extension))
        move(receipt.trashed, file(target))
        tidyTrash(receipt)
        if (!file(receipt.original).exists()) carryCreated(receipt.original, target)
        return target
    }

    fun readText(path: VaultPath): String = file(path).readText()

    fun writeText(path: VaultPath, content: String) {
        rememberCreated(path)
        writeAtomically(file(path), content)
    }

    fun created(path: VaultPath): Instant? {
        val file = file(path)
        if (!file.exists()) return null
        createdRecord.of(path)?.let { return it }
        val fromPage = if (NoteKind.ofFileName(path.fileName) == NoteKind.CANVAS) runCatching { Identifier.creationDate(readPage(path).id) }.getOrNull() else null
        return fromPage ?: Instant.ofEpochMilli(file.lastModified())
    }

    fun modified(path: VaultPath): Instant? = file(path).takeIf { it.exists() }?.let { Instant.ofEpochMilli(it.lastModified()) }

    fun rememberCreated(path: VaultPath) {
        if (NoteKind.ofFileName(path.fileName) != NoteKind.TEXT) return
        val file = file(path)
        runCatching {
            if (!file.exists()) createdRecord.set(path, clock())
            else if (createdRecord.of(path) == null) createdRecord.set(path, Instant.ofEpochMilli(file.lastModified()))
        }
    }

    private fun carryCreated(from: VaultPath, to: VaultPath) {
        if (from != to) runCatching { createdRecord.carry(from, to) }
    }

    fun readPage(path: VaultPath): Page = PageCodec.decodePage(file(path).readText())

    fun writePage(path: VaultPath, page: Page) {
        if (page.header.schemaVersion != Page.VAULT_SCHEMA_VERSION) throw CodecException.UnsupportedSchemaVersion(page.header.schemaVersion)
        writeAtomically(file(path), PageCodec.encodePage(page))
    }

    fun writeFolderRecord(folder: VaultPath, record: FolderRecord) = writeAtomically(File(file(folder), FOLDER_RECORD), PageCodec.encodeFolder(record))

    private val trashDirectory: File get() = File(File(root, APP_DIRECTORY), TRASH_DIRECTORY)

    private fun entry(path: VaultPath, file: File): VaultEntry? {
        if (!file.exists()) return null
        if (file.isDirectory) return VaultEntry.Folder(path, file.name, file.lastModified(), folderRecord(file))
        val kind = NoteKind.ofFileName(file.name)
        return if (kind != null) {
            VaultEntry.Note(path, file.name.dropLast(kind.extension.length + 1), file.lastModified(), kind)
        } else {
            VaultEntry.Attachment(path, file.name, file.lastModified(), file.length())
        }
    }

    private fun folderRecord(directory: File): FolderRecord? {
        val record = File(directory, FOLDER_RECORD)
        if (!record.isFile) return null
        return try {
            PageCodec.decodeFolder(record.readText())
        } catch (exception: CodecException) {
            null
        }
    }

    private fun available(parent: VaultPath, stem: String, extension: String, except: String? = null): String {
        val directory = file(parent)
        var candidate = stem + extension
        var counter = 2
        while (File(directory, candidate).exists() && !candidate.equals(except, ignoreCase = true)) {
            candidate = "$stem $counter$extension"
            counter++
        }
        return candidate
    }

    private fun move(source: File, target: File) {
        if (!source.exists()) throw IOException("missing $source")
        if (target.exists()) throw IOException("already there: $target")
        target.parentFile?.mkdirs()
        if (source.renameTo(target)) return
        val isCopied = try {
            if (source.isDirectory) source.copyRecursively(target, overwrite = false) else source.copyTo(target, overwrite = false).exists()
        } catch (exception: Exception) {
            false
        }
        if (!isCopied || !sameContent(source, target)) {
            target.deleteRecursively()
            throw IOException("cannot move $source; nothing was changed")
        }
        source.deleteRecursively()
    }

    private fun sameContent(source: File, target: File): Boolean {
        if (source.isFile) return target.isFile && source.length() == target.length()
        val sourceFiles = source.walkTopDown().filter { it.isFile }.associate { it.relativeTo(source).path to it.length() }
        val targetFiles = target.walkTopDown().filter { it.isFile }.associate { it.relativeTo(target).path to it.length() }
        return sourceFiles == targetFiles
    }

    private fun writeAtomically(target: File, content: String) {
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, "." + target.name + ".writing")
        temporary.writeText(content)
        if (!temporary.renameTo(target)) {
            target.delete()
            if (!temporary.renameTo(target)) throw IOException("cannot write $target")
        }
    }

    companion object {
        const val APP_DIRECTORY = ".vados"
        const val CREATED_RECORD = "created.json"
        const val TRASH_DIRECTORY = "trash"
        const val TRASH_RECEIPT = ".receipt"
        const val RENAMING_SUFFIX = ".renaming"
        const val FOLDER_RECORD = ".folder.json"
        const val UNTITLED_NOTE = "Untitled"
        const val UNTITLED_FOLDER = "New folder"
    }
}

data class TrashReceipt(val original: VaultPath, val trashed: File)

data class TrashedEntry(val receipt: TrashReceipt, val deletedAt: Long, val entry: VaultEntry?)
