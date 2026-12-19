package com.vaditim.notes

import com.vaditim.notes.vault.SyncLedger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Base64

object CloudPull {
    class Result(val written: Int, val kept: Int, val skipped: Int, val leftDeleted: Int)

    fun pull(repository: String, branch: String, token: String, root: File, ledgerFile: File): Result {
        val name = repository.trim().removePrefix("https://github.com/").trim('/')
        if (!REPOSITORY_SHAPE.matches(name)) throw IOException("Repository must read owner/name")
        val tree = request("$API/repos/$name/git/trees/${URLEncoder.encode(branch, "UTF-8")}?recursive=1", token)
        val entries = Json.parseToJsonElement(tree).jsonObject["tree"]?.jsonArray ?: throw IOException("No tree on $branch")
        var written = 0
        var kept = 0
        var skipped = 0
        var leftDeleted = 0
        val ledger = if (ledgerFile.exists()) SyncLedger.decode(ledgerFile.readText()) else SyncLedger()
        for (element in entries) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val entry = element.jsonObject
            if (entry["type"]?.jsonPrimitive?.content != "blob") continue
            val path = entry["path"]?.jsonPrimitive?.content ?: continue
            if (path.split('/').any { it.startsWith('.') && it != FOLDER_RECORD } || path.contains("..")) {
                skipped++
                continue
            }
            val size = entry["size"]?.jsonPrimitive?.longOrNull ?: 0L
            if (size > SIZE_LIMIT) {
                skipped++
                continue
            }
            val sha = entry["sha"]?.jsonPrimitive?.content ?: continue
            val target = File(root, path)
            when (ledger.decide(path, sha, target.exists())) {
                SyncLedger.Decision.KEEP -> {
                    kept++
                    continue
                }
                SyncLedger.Decision.LEFT_DELETED -> {
                    leftDeleted++
                    continue
                }
                SyncLedger.Decision.PULL -> Unit
            }
            val blob = Json.parseToJsonElement(request("$API/repos/$name/git/blobs/$sha", token)).jsonObject
            val content = blob["content"]?.jsonPrimitive?.content ?: continue
            target.parentFile?.mkdirs()
            target.writeBytes(Base64.getMimeDecoder().decode(content))
            ledger.pulled(path, sha)
            written++
        }
        ledgerFile.parentFile?.mkdirs()
        ledgerFile.writeText(ledger.encode())
        return Result(written, kept, skipped, leftDeleted)
    }

    fun ledgerFor(directory: File, repository: String, branch: String): File =
        File(directory, "sync/" + "$repository@$branch".replace(Regex("[^A-Za-z0-9_.@-]"), "_") + ".ledger")

    private fun request(address: String, token: String): String {
        repeat(ATTEMPTS - 1) { attempt ->
            try {
                return requestOnce(address, token)
            } catch (exception: IOException) {
                if (!isUnreachable(exception)) throw exception
                Thread.sleep(RETRY_PAUSE * (attempt + 1))
            }
        }
        try {
            return requestOnce(address, token)
        } catch (exception: IOException) {
            if (isUnreachable(exception)) throw IOException("No connection to GitHub")
            throw exception
        }
    }

    private fun isUnreachable(exception: IOException): Boolean =
        exception is UnknownHostException || exception is ConnectException || exception is SocketTimeoutException || exception is NoRouteToHostException

    private fun requestOnce(address: String, token: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", AGENT)
        if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
        connection.connectTimeout = TIMEOUT
        connection.readTimeout = TIMEOUT
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException(
                when (status) {
                    401 -> "GitHub refused the token"
                    404 -> "Repository or branch not found"
                    else -> "GitHub answered $status"
                },
            )
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private const val API = "https://api.github.com"
    private const val AGENT = "vados-notes-android"
    private const val FOLDER_RECORD = ".folder.json"
    private const val TIMEOUT = 20_000
    private const val ATTEMPTS = 3
    private const val RETRY_PAUSE = 1_500L
    private const val SIZE_LIMIT = 50L * 1024 * 1024
    private val REPOSITORY_SHAPE = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
}
