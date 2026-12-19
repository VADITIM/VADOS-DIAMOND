package com.vaditim.notes.vault

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject

class Tokens(private val root: JsonObject) {
    fun color(path: String): Long = parseColor(string(path))

    fun string(path: String): String = (find(path) as? JsonPrimitive)?.content ?: throw IllegalArgumentException("token $path")

    fun number(path: String): Double = (find(path) as? JsonPrimitive)?.double ?: throw IllegalArgumentException("token $path")

    fun duration(name: String): Int = number("motion.durations.$name").toInt()

    fun curve(name: String): List<Float> = numbers("motion.curves.$name").map { it.toFloat() }

    fun numbers(path: String): List<Double> = (find(path) as? JsonArray)?.map { (it as JsonPrimitive).double } ?: throw IllegalArgumentException("token $path")

    fun strings(path: String): List<String> = (find(path) as? JsonArray)?.map { (it as JsonPrimitive).content } ?: throw IllegalArgumentException("token $path")

    fun colors(path: String): List<Long> = strings(path).map(::parseColor)

    fun keys(path: String): List<String> = (find(path) as? JsonObject)?.keys?.toList() ?: emptyList()

    fun has(path: String): Boolean = find(path) != null

    private fun find(path: String): JsonElement? {
        var current: JsonElement = root
        for (segment in path.split('.')) current = (current as? JsonObject)?.get(segment) ?: return null
        return current
    }

    companion object {
        fun parse(text: String): Tokens = Tokens(Json.parseToJsonElement(text).jsonObject)

        fun parseColor(text: String): Long {
            val hex = text.removePrefix("#")
            val value = hex.toLong(16)
            return when (hex.length) {
                6 -> 0xFF000000L or value
                8 -> ((value and 0xFF) shl 24) or (value ushr 8)
                else -> throw IllegalArgumentException("colour $text")
            }
        }
    }
}
