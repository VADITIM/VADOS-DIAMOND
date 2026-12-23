package com.vaditim.notes.vault

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant

internal class CreatedRecord(private val file: File, private val write: (File, String) -> Unit) {
    fun of(path: VaultPath): Instant? = synchronized(LOCK) { read()[path.value] }

    fun set(path: VaultPath, created: Instant) = change { it[path.value] = created }

    fun carry(from: VaultPath, to: VaultPath) = change { dates ->
        val moved = dates.keys.filter { VaultPath(it).isInside(from) }
        val carried = moved.associate { to.value + it.removePrefix(from.value) to dates.getValue(it) }
        moved.forEach(dates::remove)
        dates.putAll(carried)
    }

    private fun change(edit: (MutableMap<String, Instant>) -> Unit) = synchronized(LOCK) {
        val before = read()
        val after = before.toMutableMap().also(edit)
        if (after != before) write(file, JsonObject(after.toSortedMap().mapValues { JsonPrimitive(Timestamp.format(it.value)) }).toString())
    }

    private fun read(): Map<String, Instant> {
        if (!file.isFile) return emptyMap()
        return runCatching {
            Json.parseToJsonElement(file.readText()).jsonObject.entries
                .mapNotNull { (path, value) -> Timestamp.parse(value.jsonPrimitive.content)?.let { path to it } }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    private companion object {
        val LOCK = Any()
    }
}
