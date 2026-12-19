package com.vaditim.notes.design

import android.content.Context
import com.vaditim.notes.vault.Tokens

object Design {
    private var installed: Tokens? = null

    val tokens: Tokens get() = installed ?: throw IllegalStateException("Design.install was not called")

    fun install(context: Context) {
        if (installed != null) return
        installed = Tokens.parse(context.assets.open(TOKEN_FILE).bufferedReader().use { it.readText() })
    }

    private const val TOKEN_FILE = "tokens.json"
}
