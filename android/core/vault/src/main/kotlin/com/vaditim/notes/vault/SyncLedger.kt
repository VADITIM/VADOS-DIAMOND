package com.vaditim.notes.vault

class SyncLedger(private val known: MutableMap<String, String> = HashMap()) {
    enum class Decision { PULL, KEEP, LEFT_DELETED }

    private val seen = HashSet<String>()

    fun decide(path: String, sha: String, isPresent: Boolean): Decision {
        seen += path
        val recorded = known[path]
        return when {
            isPresent -> {
                known[path] = sha
                Decision.KEEP
            }
            recorded == null || recorded != sha -> Decision.PULL
            else -> Decision.LEFT_DELETED
        }
    }

    fun pulled(path: String, sha: String) {
        known[path] = sha
    }

    fun encode(): String =
        known.filterKeys { it in seen }.toSortedMap().entries.joinToString("\n") { (path, sha) -> "$sha $path" }

    companion object {
        fun decode(text: String): SyncLedger {
            val known = HashMap<String, String>()
            for (line in text.lineSequence()) {
                val space = line.indexOf(' ')
                if (space <= 0 || space == line.length - 1) continue
                known[line.substring(space + 1)] = line.substring(0, space)
            }
            return SyncLedger(known)
        }
    }
}
