package com.vaditim.notes

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File
import java.security.SecureRandom

object VaultLocation {
    const val SHARED_FOLDER = "DIAMOND"
    private const val FORMER_FOLDER = "VADOS Notes"
    private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
    private const val PRIVATE_FOLDER = "vault"
    private const val PREFERENCES = "device"
    private const val DEVICE_KEY = "name"
    private const val DEVICE_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"
    private const val DEVICE_SUFFIX_LENGTH = 6

    val isShared: Boolean get() = Environment.isExternalStorageManager()

    fun folderName(chosen: String): String = chosen.ifEmpty { SHARED_FOLDER }

    fun root(context: Context, chosen: String): File {
        val private = File(context.filesDir, PRIVATE_FOLDER)
        if (!isShared) return private
        val documents = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val shared = File(documents, folderName(chosen))
        for (name in listOf(SHARED_FOLDER, FORMER_FOLDER)) {
            val previous = File(documents, name)
            if (shared != previous && !shared.exists() && previous.isDirectory) {
                if (!previous.renameTo(shared)) adopt(previous, shared)
            }
        }
        adopt(private, shared)
        return shared
    }

    fun label(chosen: String): String = if (isShared) "Documents/${folderName(chosen)}" else "App storage, not shared"

    fun open(context: Context, chosen: String) {
        val documentUri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE, "primary:Documents/${folderName(chosen)}")
        val folder = Intent(Intent.ACTION_VIEW).setDataAndType(documentUri, DocumentsContract.Document.MIME_TYPE_DIR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val fallback = Intent(Intent.ACTION_VIEW).setDataAndType(DocumentsContract.buildRootUri(EXTERNAL_STORAGE, "primary"), DocumentsContract.Root.MIME_TYPE_ITEM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(folder) }.recoverCatching { context.startActivity(fallback) }
    }

    fun device(context: Context): String {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        preferences.getString(DEVICE_KEY, null)?.let { return it }
        val random = SecureRandom()
        val name = "android-" + (1..DEVICE_SUFFIX_LENGTH).map { DEVICE_ALPHABET[random.nextInt(DEVICE_ALPHABET.length)] }.joinToString("")
        preferences.edit().putString(DEVICE_KEY, name).apply()
        return name
    }

    private fun adopt(private: File, shared: File) {
        val waiting = private.listFiles()?.takeIf { it.isNotEmpty() } ?: return
        shared.mkdirs()
        for (entry in waiting) {
            var target = File(shared, entry.name)
            var counter = 2
            while (target.exists()) {
                val dot = entry.name.lastIndexOf('.').takeIf { it > 0 && entry.isFile } ?: entry.name.length
                target = File(shared, entry.name.substring(0, dot) + " $counter" + entry.name.substring(dot))
                counter++
            }
            if (!entry.renameTo(target)) {
                entry.copyRecursively(target, overwrite = false)
                entry.deleteRecursively()
            }
        }
    }
}
