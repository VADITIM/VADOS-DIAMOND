package com.vaditim.notes

import com.vaditim.notes.vault.SyncChanges
import com.vaditim.notes.vault.SyncLedger
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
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
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

object CloudPull {
    private class Measured(val modified: Long, val length: Long, val sha: String)

    private val measured = ConcurrentHashMap<String, Measured>()
    private val foreign: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun pull(repository: String, branch: String, token: String, vault: Vault, ledgerFile: File): SyncChanges {
        val root = vault.root
        val name = repository.trim().removePrefix("https://github.com/").trim('/')
        if (!REPOSITORY_SHAPE.matches(name)) throw IOException("Repository must read owner/name")
        val tree = request("$API/repos/$name/git/trees/${URLEncoder.encode(branch, "UTF-8")}?recursive=1", token)
        val entries = Json.parseToJsonElement(tree).jsonObject["tree"]?.jsonArray ?: throw IOException("No tree on $branch")
        val changes = SyncChanges()
        val ledger = if (ledgerFile.exists()) SyncLedger.decode(ledgerFile.readText()) else SyncLedger()
        for (element in entries) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val entry = element.jsonObject
            if (entry["type"]?.jsonPrimitive?.content != "blob") continue
            val path = entry["path"]?.jsonPrimitive?.content ?: continue
            if (!isPullable(path)) continue
            val size = entry["size"]?.jsonPrimitive?.longOrNull ?: 0L
            if (size > SIZE_LIMIT) continue
            val sha = entry["sha"]?.jsonPrimitive?.content ?: continue
            val target = File(root, path)
            val local = shaOf(target)
            val isWanted = when (ledger.decide(path, sha, local)) {
                SyncLedger.Decision.PULL, SyncLedger.Decision.UPDATE -> true
                SyncLedger.Decision.DIFFERS -> local != null && isInRepository(name, local, token)
                SyncLedger.Decision.KEEP, SyncLedger.Decision.LEFT_DELETED -> false
            }
            if (!isWanted) continue
            val blob = Json.parseToJsonElement(request("$API/repos/$name/git/blobs/$sha", token)).jsonObject
            val content = blob["content"]?.jsonPrimitive?.content ?: continue
            if (!replace(vault, path, target, local, Base64.getMimeDecoder().decode(content))) continue
            ledger.pulled(path, sha)
            if (local == null) changes.added += path else changes.updated += path
        }
        ledgerFile.parentFile?.mkdirs()
        ledgerFile.writeText(ledger.encode())
        return changes
    }

    private fun replace(vault: Vault, path: String, target: File, expected: String?, content: ByteArray): Boolean {
        val directory = target.parentFile ?: return false
        directory.mkdirs()
        val waiting = File(directory, ".${target.name}$WAITING_SUFFIX")
        try {
            waiting.writeBytes(content)
            if (shaOf(target) != expected) return false
            if (expected != null) vault.rememberCreated(VaultPath(path))
            Files.move(waiting.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            return true
        } finally {
            waiting.delete()
        }
    }

    private fun shaOf(file: File): String? {
        if (!file.isFile) return if (file.exists()) "" else null
        val modified = file.lastModified()
        val length = file.length()
        measured[file.path]?.let { if (it.modified == modified && it.length == length) return it.sha }
        val sha = SyncLedger.blobSha(file.readBytes())
        measured[file.path] = Measured(modified, length, sha)
        return sha
    }

    private fun isInRepository(name: String, sha: String, token: String): Boolean {
        if (sha.isEmpty() || sha in foreign) return false
        val connection = connect("$API/repos/$name/git/blobs/$sha", token)
        connection.requestMethod = "HEAD"
        try {
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_FOUND) foreign += sha
            return status in 200..299
        } catch (exception: IOException) {
            return false
        } finally {
            connection.disconnect()
        }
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

    private fun connect(address: String, token: String): HttpURLConnection {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", AGENT)
        if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
        connection.connectTimeout = TIMEOUT
        connection.readTimeout = TIMEOUT
        return connection
    }

    private fun requestOnce(address: String, token: String): String {
        val connection = connect(address, token)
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
    private const val AGENT = "diamond-android"
    private fun isPullable(path: String): Boolean {
        if (path.contains("..")) return false
        if (path.startsWith(ASSET_PREFIX)) return !path.removePrefix(ASSET_PREFIX).contains('/')
        return path.split('/').none { it.startsWith('.') && it != FOLDER_RECORD }
    }

    private const val WAITING_SUFFIX = ".waiting"
    private const val ASSET_PREFIX = ".vados/assets/"
    private const val FOLDER_RECORD = ".folder.json"
    private const val TIMEOUT = 20_000
    private const val ATTEMPTS = 3
    private const val RETRY_PAUSE = 1_500L
    private const val SIZE_LIMIT = 50L * 1024 * 1024
    private val REPOSITORY_SHAPE = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
}
