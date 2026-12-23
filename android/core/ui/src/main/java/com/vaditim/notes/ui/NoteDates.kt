package com.vaditim.notes.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class NoteDates(val created: String, val edited: String)

@Composable
fun rememberNoteDates(vault: Vault, path: VaultPath, revision: Any? = null): NoteDates? {
    val dates by produceState<NoteDates?>(null, vault, path, revision) {
        value = withContext(Dispatchers.IO) {
            val created = vault.created(path) ?: return@withContext null
            val modified = vault.modified(path) ?: return@withContext null
            NoteDates(shown(created), shown(maxOf(created, modified)))
        }
    }
    return dates
}

private fun shown(instant: Instant): String = FORMAT.format(instant.atZone(ZoneId.systemDefault()))

private val FORMAT = DateTimeFormatter.ofPattern("dd/MM/yy HH:mm")
