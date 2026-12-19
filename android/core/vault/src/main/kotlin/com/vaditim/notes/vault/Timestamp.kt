package com.vaditim.notes.vault

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

object Timestamp {
    private val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    fun now(): Instant = rounded(Instant.now())

    fun rounded(instant: Instant): Instant = Instant.ofEpochMilli(instant.toEpochMilli())

    fun format(instant: Instant): String = formatter.format(instant)

    fun parse(text: String): Instant? = try {
        Instant.parse(text)
    } catch (exception: DateTimeParseException) {
        null
    }
}
