package com.vaditim.notes.explorer

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.vaditim.notes.ui.UndoOffer
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultEntry
import com.vaditim.notes.vault.VaultNode
import com.vaditim.notes.vault.VaultPath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExplorerSection(val glyph: String, val label: String) {
    FILES("folder_solid", "Files"),
    RECENT("clock", "Recent"),
    SEARCH("search_solid", "Search"),
}

enum class EntryKind(val glyph: String, val label: String, val heading: String) {
    FOLDER("folder", "Folders", "Folders"),
    TEXT("note", ".md", "Text notes"),
    CANVAS("pen", ".vnote", "Canvas notes"),
    FILE("paper", "Files", "Files");

    companion object {
        fun of(entry: VaultEntry): EntryKind = when (entry) {
            is VaultEntry.Folder -> FOLDER
            is VaultEntry.Note -> if (entry.kind == com.vaditim.notes.vault.NoteKind.TEXT) TEXT else CANVAS
            is VaultEntry.Attachment -> FILE
        }
    }
}

data class ExplorerRow(
    val entry: VaultEntry,
    val depth: Int,
    val guide: String,
    val isExpanded: Boolean,
    val caption: String = "",
    val heading: String = "",
    val isHidden: Boolean = false,
    val items: Int = 0,
    val folders: Int = 0,
)

data class HeldRow(val entry: VaultEntry, val anchor: Rect, val finger: Offset, val isCard: Boolean = false, val caption: String = "", val counts: Pair<Int, Int>? = null)

@Stable
class ExplorerState(val vault: Vault, private val coroutines: CoroutineScope) {
    private val trees = mutableStateMapOf<VaultPath, List<VaultNode>>()
    private val selected = mutableStateMapOf<VaultPath, VaultPath>()
    var expanded by mutableStateOf(setOf<VaultPath>())
        private set
    var section by mutableStateOf(ExplorerSection.FILES)
    var query by mutableStateOf("")
    var held by mutableStateOf<HeldRow?>(null)
    var moving by mutableStateOf<VaultEntry?>(null)
        private set
    var undo by mutableStateOf<UndoOffer?>(null)
    var failure by mutableStateOf<String?>(null)
    var generation by mutableStateOf(0)
        private set
    var found by mutableStateOf<List<VaultEntry>>(emptyList())
        private set
    var lifted by mutableStateOf<VaultPath?>(null)
    var filters by mutableStateOf(setOf<EntryKind>())
    var isShowingHidden by mutableStateOf(false)
    var revealMark = 0L
        private set
    var revealFrom = 0
        private set

    fun markReveal(from: Int = 0) {
        revealMark = SystemClock.uptimeMillis()
        revealFrom = from
    }
    private val loading = HashMap<VaultPath, Job>()
    private var searching: Job? = null

    fun refresh(scope: VaultPath) {
        loading[scope]?.cancel()
        loading[scope] = coroutines.launch {
            val tree = try {
                withContext(Dispatchers.IO) { vault.tree(scope) }
            } catch (exception: Exception) {
                failure = exception.message ?: exception.javaClass.simpleName
                return@launch
            }
            if (scope !in trees) markReveal()
            trees[scope] = tree
            generation++
        }
    }

    fun refreshAll() {
        trees.keys.toList().forEach(::refresh)
    }

    fun isLoaded(scope: VaultPath): Boolean = scope in trees

    fun search(scope: VaultPath) {
        searching?.cancel()
        val needle = query
        if (needle.isBlank()) {
            found = emptyList()
            return
        }
        searching = coroutines.launch {
            delay(SEARCH_PAUSE_MILLISECONDS)
            found = try {
                withContext(Dispatchers.IO) { vault.search(needle, scope) }
            } catch (exception: Exception) {
                emptyList()
            }
        }
    }

    fun tree(scope: VaultPath): List<VaultNode> = trees[scope] ?: emptyList()

    fun selectedFolder(scope: VaultPath): VaultPath = selected[scope] ?: scope

    fun select(scope: VaultPath, folder: VaultPath) {
        selected[scope] = folder
    }

    fun rows(scope: VaultPath, section: ExplorerSection, showsAttachments: Boolean, hidden: Set<String> = emptySet()): List<ExplorerRow> {
        val shown: (VaultEntry) -> Boolean = { showsAttachments || it !is VaultEntry.Attachment }
        fun isHidden(entry: VaultEntry) = !scope.isRoot && entry.path.value in hidden
        val visibleHidden: (VaultEntry) -> Boolean = { !isHidden(it) || isShowingHidden }
        return when (section) {
            ExplorerSection.FILES -> {
                val chosen = filters
                if (chosen.isNotEmpty() && EntryKind.FOLDER !in chosen && !scope.isRoot) return flatRows(scope, chosen, shown, visibleHidden, ::isHidden)
                val keep: (VaultEntry) -> Boolean = { chosen.isEmpty() || scope.isRoot || EntryKind.of(it) in chosen }
                val rows = mutableListOf<ExplorerRow>()
                fun walk(nodes: List<VaultNode>, depth: Int, prefix: String) {
                    val visible = nodes.filter { shown(it.entry) && visibleHidden(it.entry) && keep(it.entry) }
                        .sortedBy { EntryKind.of(it.entry).ordinal }
                    visible.forEachIndexed { index, node ->
                        val isLast = index == visible.lastIndex
                        val guide = if (depth == 0) "" else prefix + if (isLast) "└─ " else "├─ "
                        val isExpanded = node.entry.path in expanded
                        val children = node.children.filter { shown(it.entry) && visibleHidden(it.entry) }
                        rows += ExplorerRow(
                            node.entry,
                            depth,
                            guide,
                            isExpanded,
                            isHidden = isHidden(node.entry),
                            items = children.count { it.entry !is VaultEntry.Folder },
                            folders = children.count { it.entry is VaultEntry.Folder },
                        )
                        if (isExpanded) walk(node.children, depth + 1, if (depth == 0) "" else prefix + if (isLast) "   " else "│  ")
                    }
                }
                walk(tree(scope), 0, "")
                withKindHeadings(rows)
            }
            ExplorerSection.RECENT -> {
                val notes = mutableListOf<VaultEntry.Note>()
                fun gather(nodes: List<VaultNode>): Unit = nodes.forEach { node ->
                    if (!visibleHidden(node.entry)) return@forEach
                    (node.entry as? VaultEntry.Note)?.let(notes::add)
                    gather(node.children)
                }
                gather(tree(scope))
                var previous = ""
                notes.sortedByDescending { it.modified }.take(RECENT_LIMIT).map { note ->
                    val group = RecentGroups.of(note.modified)
                    val heading = if (group != previous) group else ""
                    previous = group
                    ExplorerRow(note, 0, "", false, caption(note, scope), heading = heading)
                }
            }
            ExplorerSection.SEARCH -> if (query.isBlank()) emptyList() else found.filter { shown(it) && visibleHidden(it) }.map { ExplorerRow(it, 0, "", false, caption(it, scope)) }
        }
    }

    private fun flatRows(
        scope: VaultPath,
        chosen: Set<EntryKind>,
        shown: (VaultEntry) -> Boolean,
        visibleHidden: (VaultEntry) -> Boolean,
        isHidden: (VaultEntry) -> Boolean,
    ): List<ExplorerRow> {
        val gathered = mutableListOf<VaultEntry>()
        fun gather(nodes: List<VaultNode>): Unit = nodes.forEach { node ->
            if (!visibleHidden(node.entry)) return@forEach
            if (shown(node.entry) && EntryKind.of(node.entry) in chosen) gathered += node.entry
            gather(node.children)
        }
        gather(tree(scope))
        val rows = gathered.sortedWith(compareBy<VaultEntry> { EntryKind.of(it).ordinal }.thenBy { it.name.lowercase() })
            .map { ExplorerRow(it, 0, "", false, caption(it, scope), isHidden = isHidden(it)) }
        return withKindHeadings(rows)
    }

    private fun withKindHeadings(rows: List<ExplorerRow>): List<ExplorerRow> {
        val kinds = rows.filter { it.depth == 0 }.map { EntryKind.of(it.entry) }.distinct()
        if (kinds.size < 2) return rows
        var previous: EntryKind? = null
        return rows.map { row ->
            if (row.depth != 0) return@map row
            val kind = EntryKind.of(row.entry)
            val heading = if (kind != previous) kind.heading else ""
            previous = kind
            if (heading.isEmpty()) row else row.copy(heading = heading)
        }
    }

    fun toggleFilter(kind: EntryKind) {
        filters = if (kind in filters) filters - kind else filters + kind
        markReveal()
    }

    fun revealHidden() {
        isShowingHidden = !isShowingHidden
        markReveal()
    }

    private fun caption(entry: VaultEntry, scope: VaultPath): String {
        val parent = entry.path.parent
        if (parent == scope) return ""
        return parent.value.removePrefix(scope.value).trimStart('/')
    }

    fun toggle(scope: VaultPath, folder: VaultEntry.Folder, rank: Int = 0) {
        if (folder.path in expanded) {
            expanded = expanded.filterNot { it.isInside(folder.path) }.toSet()
            selected[scope] = folder.path.parent
        } else {
            selected[scope] = folder.path
            markReveal(rank + 1)
            expanded = expanded + folder.path
        }
    }

    var trash by mutableStateOf<List<com.vaditim.notes.vault.TrashedEntry>>(emptyList())
        private set

    fun loadTrash(scope: VaultPath) {
        coroutines.launch {
            val since = System.currentTimeMillis() - TRASH_WINDOW_MILLISECONDS
            trash = try {
                withContext(Dispatchers.IO) { vault.trashed(since) }.filter { scope.isRoot || it.receipt.original.isInside(scope) }
            } catch (exception: Exception) {
                emptyList()
            }
        }
    }

    fun restoreTrashed(scope: VaultPath, item: com.vaditim.notes.vault.TrashedEntry, into: VaultPath? = null) {
        attempt {
            vault.restore(item.receipt, into)
            refresh(scope)
        }
        loadTrash(scope)
    }

    fun purgeTrashed(scope: VaultPath, item: com.vaditim.notes.vault.TrashedEntry) {
        attempt { vault.purge(item.receipt) }
        loadTrash(scope)
    }

    fun setIcon(scope: VaultPath, folder: VaultEntry.Folder, glyph: String?) {
        attempt {
            vault.writeFolderRecord(folder.path, record(folder).copy(icon = glyph))
            refresh(scope)
        }
    }

    fun setColor(scope: VaultPath, folder: VaultEntry.Folder, color: String?) {
        attempt {
            vault.writeFolderRecord(folder.path, record(folder).copy(color = color))
            refresh(scope)
        }
    }

    fun setImageIcon(scope: VaultPath, folder: VaultEntry.Folder, picture: ByteArray) {
        attempt {
            java.io.File(vault.file(folder.path), ICON_FILE).writeBytes(picture)
            vault.writeFolderRecord(folder.path, record(folder).copy(icon = IMAGE_ICON))
            refresh(scope)
        }
    }

    fun reorder(scope: VaultPath, ordered: List<VaultEntry.Folder>) {
        attempt {
            ordered.forEachIndexed { index, folder ->
                if (folder.record?.order != index) vault.writeFolderRecord(folder.path, record(folder).copy(order = index))
            }
            refresh(scope)
        }
    }

    private fun record(folder: VaultEntry.Folder): com.vaditim.notes.vault.FolderRecord =
        (folder.record ?: com.vaditim.notes.vault.FolderRecord(updated = com.vaditim.notes.vault.Timestamp.now(), device = vault.device))
            .copy(updated = com.vaditim.notes.vault.Timestamp.now(), device = vault.device)

    fun createFolder(scope: VaultPath, parent: VaultPath, name: String): VaultPath? = attempt {
        vault.createFolder(parent, name).also { reveal(scope, it) }
    }

    fun createText(scope: VaultPath, parent: VaultPath, name: String): VaultPath? = attempt {
        vault.createTextNote(parent, name).also { reveal(scope, it) }
    }

    fun createCanvas(scope: VaultPath, parent: VaultPath, name: String): VaultPath? = attempt {
        vault.createCanvasNote(parent, name).also { reveal(scope, it) }
    }

    fun rename(scope: VaultPath, entry: VaultEntry, name: String, onRenamed: (VaultPath) -> Unit = {}): VaultPath? = attempt {
        vault.rename(entry.path, name).also { renamed ->
            if (renamed == entry.path) return@also
            remap(entry.path, renamed)
            com.vaditim.notes.design.Preferences.moveHidden(entry.path.value, renamed.value)
            val viewed = if (scope.isInside(entry.path) && !entry.path.isRoot) VaultPath(renamed.value + scope.value.removePrefix(entry.path.value)) else scope
            refresh(viewed)
            if (viewed != scope) refresh(entry.path.parent)
            undo = UndoOffer("Renamed to ${renamed.fileName}", revert = {
                attempt {
                    val back = vault.rename(renamed, entry.name)
                    remap(renamed, back)
                    com.vaditim.notes.design.Preferences.moveHidden(renamed.value, back.value)
                    refresh(entry.path.parent)
                    refreshAll()
                    if (viewed != scope) onRenamed(back)
                }
            })
        }
    }

    private fun reveal(scope: VaultPath, path: VaultPath) {
        val parent = path.parent
        if (parent.isInside(scope) && parent != scope) expanded = expanded + ancestors(parent, scope)
        refresh(scope)
    }

    fun delete(scope: VaultPath, entry: VaultEntry) {
        attempt {
            val receipt = vault.delete(entry.path)
            refresh(scope)
            undo = UndoOffer("Deleted ${entry.name}", revert = {
                attempt {
                    vault.restore(receipt)
                    refresh(scope)
                }
            })
        }
    }

    fun startMoving(scope: VaultPath, entry: VaultEntry) {
        moving = entry
        selected[scope] = entry.path.parent
    }

    fun cancelMoving() {
        moving = null
    }

    fun finishMoving(scope: VaultPath) {
        val entry = moving ?: return
        moving = null
        val destination = selectedFolder(scope)
        attempt {
            val origin = entry.path.parent
            val moved = vault.move(entry.path, destination)
            remap(entry.path, moved)
            com.vaditim.notes.design.Preferences.moveHidden(entry.path.value, moved.value)
            if (destination != scope) expanded = expanded + ancestors(destination, scope)
            refresh(scope)
            if (moved != entry.path) {
                undo = UndoOffer("Moved ${entry.name}", revert = {
                    attempt {
                        vault.move(moved, origin)
                        refresh(scope)
                    }
                })
            }
        }
    }

    private fun ancestors(path: VaultPath, scope: VaultPath): Set<VaultPath> {
        val result = mutableSetOf<VaultPath>()
        var current = path
        while (current != scope && !current.isRoot) {
            result += current
            current = current.parent
        }
        return result
    }

    private fun remap(from: VaultPath, to: VaultPath) {
        fun moved(path: VaultPath) = if (path.isInside(from) && !from.isRoot) VaultPath(to.value + path.value.removePrefix(from.value)) else path
        expanded = expanded.map(::moved).toSet()
        selected.keys.toList().forEach { key -> selected[key] = moved(selected.getValue(key)) }
    }

    private fun <Result> attempt(work: () -> Result): Result? = try {
        work()
    } catch (exception: Exception) {
        failure = exception.message ?: exception.javaClass.simpleName
        null
    }

    private object RecentGroups {
        fun of(modified: Long): String {
            val zone = java.time.ZoneId.systemDefault()
            val today = java.time.LocalDate.now(zone)
            val day = java.time.Instant.ofEpochMilli(modified).atZone(zone).toLocalDate()
            val days = java.time.temporal.ChronoUnit.DAYS.between(day, today)
            return when {
                days <= 0L -> "Today"
                days == 1L -> "Yesterday"
                days < WEEK_DAYS -> "Last week"
                day.year == today.year -> day.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                else -> day.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) + " " + day.year
            }
        }

        const val WEEK_DAYS = 7L
    }

    private companion object {
        const val RECENT_LIMIT = 40
        const val SEARCH_PAUSE_MILLISECONDS = 160L
        const val TRASH_WINDOW_MILLISECONDS = 7L * 24 * 60 * 60 * 1000
    }
}
