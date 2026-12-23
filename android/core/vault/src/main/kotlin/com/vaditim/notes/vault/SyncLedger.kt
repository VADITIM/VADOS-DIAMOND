package com.vaditim.notes.vault

import java.security.MessageDigest

class SyncLedger(private val known: MutableMap<String, String> = HashMap()) {
    enum class Decision { PULL, UPDATE, KEEP, DIFFERS, LEFT_DELETED }

    private val seen = HashSet<String>()

    fun decide(path: String, sha: String, local: String?): Decision {
        seen += path
        val recorded = known[path]
        return when {
            local == null -> if (recorded == sha) Decision.LEFT_DELETED else Decision.PULL
            local == sha -> {
                known[path] = sha
                Decision.KEEP
            }
            local == recorded -> Decision.UPDATE
            else -> {
                known[path] = sha
                Decision.DIFFERS
            }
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

        fun blobSha(content: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-1")
            digest.update("blob ${content.size}\u0000".toByteArray())
            return digest.digest(content).joinToString("") { "%02x".format(it) }
        }
    }
}
