package com.vaditim.notes.vault

import java.security.SecureRandom
import java.time.Instant
import java.util.Random

object Identifier {
    const val NOTEBOOK_PREFIX = "nb"
    const val PAGE_PREFIX = "p"
    const val ELEMENT_PREFIX = "e"
    const val GROUP_PREFIX = "g"

    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val TIME_CHARACTER_COUNT = 10
    private const val RANDOM_CHARACTER_COUNT = 16
    private val sharedRandom = SecureRandom()

    fun make(prefix: String, date: Instant = Instant.now(), random: Random = sharedRandom): String {
        val milliseconds = maxOf(0L, date.toEpochMilli())
        val builder = StringBuilder(prefix.length + 1 + TIME_CHARACTER_COUNT + RANDOM_CHARACTER_COUNT)
        builder.append(prefix).append('_')
        for (position in TIME_CHARACTER_COUNT - 1 downTo 0) {
            builder.append(ALPHABET[((milliseconds ushr (position * 5)) and 31L).toInt()])
        }
        repeat(RANDOM_CHARACTER_COUNT) { builder.append(ALPHABET[random.nextInt(32)]) }
        return builder.toString()
    }

    fun creationDate(identifier: String): Instant? {
        val separator = identifier.indexOf('_')
        if (separator < 0) return null
        val characters = identifier.substring(separator + 1).take(TIME_CHARACTER_COUNT)
        if (characters.length != TIME_CHARACTER_COUNT) return null
        var milliseconds = 0L
        for (character in characters) {
            val value = ALPHABET.indexOf(character)
            if (value < 0) return null
            milliseconds = (milliseconds shl 5) or value.toLong()
        }
        return Instant.ofEpochMilli(milliseconds)
    }

    fun hasPrefix(prefix: String, identifier: String): Boolean =
        identifier.startsWith(prefix + "_") && identifier.length > prefix.length + 1
}
