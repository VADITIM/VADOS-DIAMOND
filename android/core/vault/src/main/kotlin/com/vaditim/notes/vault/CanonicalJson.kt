package com.vaditim.notes.vault

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal

object CanonicalJson {
    fun compact(element: JsonElement): String = StringBuilder().also { writeCompact(element, it) }.toString()

    fun pretty(element: JsonElement): String = StringBuilder().also { writePretty(element, it, 0) }.toString()

    fun number(value: Double): String {
        if (value.isNaN() || value.isInfinite()) throw CodecException.Invalid("number $value")
        if (value == Math.rint(value) && kotlin.math.abs(value) < 1e15) return value.toLong().toString()
        val text = value.toString()
        return if (text.contains('E')) BigDecimal(text).stripTrailingZeros().toPlainString() else text
    }

    fun string(value: String): String {
        val builder = StringBuilder(value.length + 2)
        builder.append('"')
        for (character in value) {
            when (character) {
                '"' -> builder.append("\\\"")
                '\\' -> builder.append("\\\\")
                '\n' -> builder.append("\\n")
                '\r' -> builder.append("\\r")
                '\t' -> builder.append("\\t")
                '\b' -> builder.append("\\b")
                '\u000C' -> builder.append("\\f")
                else -> if (character < ' ') builder.append(String.format("\\u%04x", character.code)) else builder.append(character)
            }
        }
        builder.append('"')
        return builder.toString()
    }

    private fun primitive(primitive: JsonPrimitive): String = when {
        primitive is JsonNull -> "null"
        primitive.isString -> string(primitive.content)
        else -> primitive.content
    }

    private fun writeCompact(element: JsonElement, builder: StringBuilder) {
        when (element) {
            is JsonObject -> {
                builder.append('{')
                element.keys.sorted().forEachIndexed { index, key ->
                    if (index > 0) builder.append(',')
                    builder.append(string(key)).append(':')
                    writeCompact(element.getValue(key), builder)
                }
                builder.append('}')
            }
            is JsonArray -> {
                builder.append('[')
                element.forEachIndexed { index, item ->
                    if (index > 0) builder.append(',')
                    writeCompact(item, builder)
                }
                builder.append(']')
            }
            is JsonPrimitive -> builder.append(primitive(element))
        }
    }

    private fun writePretty(element: JsonElement, builder: StringBuilder, depth: Int) {
        val indent = "  ".repeat(depth + 1)
        val closing = "  ".repeat(depth)
        when (element) {
            is JsonObject -> {
                if (element.isEmpty()) {
                    builder.append("{\n\n").append(closing).append('}')
                    return
                }
                builder.append("{\n")
                element.keys.sorted().forEachIndexed { index, key ->
                    if (index > 0) builder.append(",\n")
                    builder.append(indent).append(string(key)).append(" : ")
                    writePretty(element.getValue(key), builder, depth + 1)
                }
                builder.append('\n').append(closing).append('}')
            }
            is JsonArray -> {
                if (element.isEmpty()) {
                    builder.append("[\n\n").append(closing).append(']')
                    return
                }
                builder.append("[\n")
                element.forEachIndexed { index, item ->
                    if (index > 0) builder.append(",\n")
                    builder.append(indent)
                    writePretty(item, builder, depth + 1)
                }
                builder.append('\n').append(closing).append(']')
            }
            is JsonPrimitive -> builder.append(primitive(element))
        }
    }
}
