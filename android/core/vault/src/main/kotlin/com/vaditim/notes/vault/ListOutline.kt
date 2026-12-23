package com.vaditim.notes.vault

enum class BulletShape {
    FILLED_DOT,
    OUTLINE_DOT,
    FILLED_SQUARE,
    OUTLINE_SQUARE,
    FILLED_TRIANGLE,
    OUTLINE_TRIANGLE;

    companion object {
        fun ofLevel(level: Int): BulletShape = entries[level.mod(entries.size)]
    }
}

data class ListLine(
    val start: Int,
    val end: Int,
    val markerStart: Int,
    val markerEnd: Int,
    val contentStart: Int,
    val columns: Int,
    val indentation: Int,
    val level: Int,
    val number: Int?,
    val list: Int,
    val isContinuation: Boolean = false,
)

object ListOutline {
    val PREFIX = Regex("^([ \\t]*)([-*+]|(\\d{1,9})[.)])[ \\t]+(?:\\[[ xX]\\][ \\t]+)?")
    private val FENCE = Regex("^[ \\t]*(```|~~~)")
    private val OWN_BLOCK = Regex("^[ \\t]*(?:#{1,6}[ \\t]|>|(?:-{3,}|\\*{3,}|_{3,}|={3,})[ \\t]*$)")
    private const val TAB_COLUMNS = 4
    private const val LEVEL_COLUMNS = 4
    private const val ROMAN_LIMIT = 3999
    private val ROMAN = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC",
        50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
    )

    fun lines(text: String): List<ListLine> = buildList {
        val parents = ArrayDeque<Int>()
        var owner: ListLine? = null
        var isFenced = false
        var list = 0
        var lineStart = MarkdownStyles.frontMatterEnd(text)
        while (lineStart < text.length) {
            val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
            val line = text.substring(lineStart, lineEnd)
            val isFence = FENCE.containsMatchIn(line)
            val match = if (isFenced || isFence) null else PREFIX.find(line)
            val leading = line.takeWhile { it == ' ' || it == '\t' }
            when {
                isFence || isFenced -> {
                    if (isFence) isFenced = !isFenced
                    owner = null
                }
                match != null -> {
                    val indentation = width(leading)
                    while (parents.isNotEmpty() && parents.last() >= indentation) parents.removeLast()
                    val level = maxOf(parents.size, indentation / LEVEL_COLUMNS)
                    parents.addLast(indentation)
                    val marker = match.groups[2]!!.range
                    val item = ListLine(
                        start = lineStart,
                        end = lineEnd,
                        markerStart = lineStart + marker.first,
                        markerEnd = lineStart + marker.last + 1,
                        contentStart = lineStart + match.range.last + 1,
                        columns = width(match.value),
                        indentation = indentation,
                        level = level,
                        number = match.groups[3]?.value?.toInt(),
                        list = list,
                    )
                    add(item)
                    owner = item
                }
                line.isBlank() -> owner = null
                owner != null && !OWN_BLOCK.containsMatchIn(line) -> add(
                    owner.copy(
                        start = lineStart,
                        end = lineEnd,
                        markerStart = lineStart,
                        markerEnd = lineStart,
                        contentStart = lineStart + leading.length,
                        number = null,
                        isContinuation = true,
                    ),
                )
                else -> {
                    owner = null
                    if (leading.isEmpty()) {
                        parents.clear()
                        list++
                    }
                }
            }
            lineStart = lineEnd + 1
        }
    }

    fun numberAt(text: String, lineStart: Int): Int {
        val items = lines(text).filter { !it.isContinuation }
        val index = items.indexOfFirst { it.start == lineStart }
        if (index < 0) return 1
        val item = items[index]
        val previous = items.subList(0, index).lastOrNull { it.list != item.list || it.indentation <= item.indentation } ?: return 1
        if (previous.list != item.list || previous.indentation < item.indentation) return 1
        return (previous.number ?: 0) + 1
    }

    fun numeral(number: Int, level: Int): String = when {
        level <= 0 || number !in 1..ROMAN_LIMIT -> number.toString()
        level == 1 -> roman(number)
        else -> roman(number).lowercase()
    }

    private fun roman(number: Int): String = buildString {
        var rest = number
        for ((value, letters) in ROMAN) {
            while (rest >= value) {
                append(letters)
                rest -= value
            }
        }
    }

    private fun width(prefix: String): Int = prefix.sumOf { if (it == '\t') TAB_COLUMNS else 1 }
}
