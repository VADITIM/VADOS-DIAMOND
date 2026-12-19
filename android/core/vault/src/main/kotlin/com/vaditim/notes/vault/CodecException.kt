package com.vaditim.notes.vault

sealed class CodecException(message: String) : Exception(message) {
    class UnsupportedSchemaVersion(val version: Int) : CodecException("schema_version $version")
    class Malformed(detail: String) : CodecException(detail)
    class Invalid(detail: String) : CodecException(detail)
}
