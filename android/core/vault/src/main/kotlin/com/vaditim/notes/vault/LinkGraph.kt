package com.vaditim.notes.vault

import java.net.URLDecoder

data class GraphNode(val path: VaultPath?, val name: String, val kind: NoteKind?, val length: Int = 0) {
    val isUnresolved: Boolean get() = path == null
}

data class GraphEdge(val from: Int, val to: Int)

class LinkGraph(val nodes: List<GraphNode>, val edges: List<GraphEdge>) {
    val degrees: IntArray by lazy {
        val counts = IntArray(nodes.size)
        edges.forEach { edge ->
            counts[edge.from]++
            counts[edge.to]++
        }
        counts
    }

    fun neighbours(index: Int): Set<Int> = edges.mapNotNullTo(HashSet()) { edge ->
        when (index) {
            edge.from -> edge.to
            edge.to -> edge.from
            else -> null
        }
    }
}

object Links {
    private val wiki = Regex("""!?\[\[([^\[\]|#^\n]+)(?:[#^][^\[\]|\n]*)?(?:\|[^\[\]\n]*)?]]""")
    private val markdown = Regex("""\[[^\]\n]*]\(<?([^)<>\n]+?)>?(?:#[^)\n]*)?\)""")
    private val fence = Regex("""```[\s\S]*?(```|$)""")
    private val inline = Regex("""`[^`\n]*`""")

    fun targets(text: String): List<String> {
        val prose = inline.replace(fence.replace(text, " "), " ")
        val found = mutableListOf<String>()
        wiki.findAll(prose).forEach { found += it.groupValues[1].trim() }
        markdown.findAll(prose).forEach { match ->
            val target = match.groupValues[1].trim()
            if (!target.contains("://") && !target.startsWith("mailto:")) found += decoded(target)
        }
        return found.filter { it.isNotEmpty() }
    }

    private fun decoded(target: String): String = try {
        URLDecoder.decode(target.replace("+", "%2B"), "UTF-8")
    } catch (exception: IllegalArgumentException) {
        target
    }
}

fun Vault.linkGraph(scope: VaultPath = VaultPath.ROOT): LinkGraph {
    val notes = mutableListOf<VaultEntry.Note>()
    fun gather(nodes: List<VaultNode>): Unit = nodes.forEach { node ->
        (node.entry as? VaultEntry.Note)?.let(notes::add)
        gather(node.children)
    }
    gather(tree(scope))
    val nodes = notes.map { GraphNode(it.path, it.name, it.kind) }.toMutableList()
    val byPath = HashMap<String, Int>()
    val byStem = HashMap<String, MutableList<Int>>()
    notes.forEachIndexed { index, note ->
        val relative = note.path.value.removePrefix(scope.value).trimStart('/')
        byPath[relative.lowercase()] = index
        byPath[relative.removeSuffix("." + note.kind.extension).lowercase()] = index
        byStem.getOrPut(note.name.lowercase()) { mutableListOf() } += index
    }
    val unresolved = HashMap<String, Int>()
    val edges = LinkedHashSet<GraphEdge>()

    fun resolve(source: VaultEntry.Note, target: String): Int {
        val clean = target.trim().trimStart('/').removePrefix("./")
        val folder = source.path.parent.value.removePrefix(scope.value).trimStart('/')
        val joined = normalised(if (folder.isEmpty()) clean else "$folder/$clean")
        byPath[joined.lowercase()]?.let { return it }
        byPath[clean.lowercase()]?.let { return it }
        val stem = clean.substringAfterLast('/').let { name ->
            NoteKind.entries.firstOrNull { name.endsWith("." + it.extension, ignoreCase = true) }?.let { name.dropLast(it.extension.length + 1) } ?: name
        }
        byStem[stem.lowercase()]?.let { candidates ->
            return candidates.firstOrNull { notes[it].path.parent == source.path.parent } ?: candidates.first()
        }
        return unresolved.getOrPut(stem.lowercase()) {
            nodes += GraphNode(null, stem, null)
            nodes.lastIndex
        }
    }

    notes.forEachIndexed { index, note ->
        val text = try {
            when (note.kind) {
                NoteKind.TEXT -> readText(note.path)
                NoteKind.CANVAS -> readPage(note.path).elements.filter { !it.deleted }.mapNotNull { it.content }.joinToString("\n")
            }
        } catch (exception: Exception) {
            ""
        }
        val pictureBytes = MarkdownImages.find(text).sumOf { it.dataEnd - it.dataStart }
        nodes[index] = nodes[index].copy(length = text.length - pictureBytes)
        Links.targets(text).forEach { target ->
            val other = resolve(note, target)
            if (other != index) edges += GraphEdge(minOf(index, other), maxOf(index, other))
        }
    }
    return LinkGraph(nodes, edges.toList())
}

private fun normalised(path: String): String {
    val parts = ArrayDeque<String>()
    path.split('/').forEach { part ->
        when (part) {
            "", "." -> Unit
            ".." -> parts.removeLastOrNull()
            else -> parts.addLast(part)
        }
    }
    return parts.joinToString("/")
}
