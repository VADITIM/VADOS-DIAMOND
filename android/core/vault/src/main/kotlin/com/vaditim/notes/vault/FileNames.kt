package com.vaditim.notes.vault

object FileNames {
    private const val FORBIDDEN = "/\\:*?\"<>|"
    const val MAXIMUM_LENGTH = 200

    fun isValid(name: String): Boolean =
        name.isNotBlank() &&
            name.length <= MAXIMUM_LENGTH &&
            !name.startsWith('.') &&
            !name.endsWith('.') &&
            !name.endsWith(' ') &&
            name.none { it in FORBIDDEN || it < ' ' }

    fun cleaned(name: String): String = name.filter { it !in FORBIDDEN && it >= ' ' }.trim().trimStart('.').trimEnd('.', ' ').take(MAXIMUM_LENGTH)
}
