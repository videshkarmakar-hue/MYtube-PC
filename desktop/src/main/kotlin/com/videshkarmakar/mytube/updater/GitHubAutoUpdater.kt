package com.videshkarmakar.mytube.updater

import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture

data class AppRelease(
    val version: String,
    val downloadUrl: String,
    val fileName: String,
    val sha256: String?
)

sealed class UpdateResult {
    data object UpToDate : UpdateResult()
    data class Available(val release: AppRelease) : UpdateResult()
    data object MissingExe : UpdateResult()
    data class Failed(val reason: String) : UpdateResult()
}

object GitHubAutoUpdater {

    private const val OWNER = "videshkarmakar-hue"
    private const val REPO = "MYtube-PC"

    // The installed desktop application's version: jpackage's, or the build's fallback.
    val CURRENT_VERSION: String =
        System.getProperty("jpackage.app-version")?.takeIf { it.isNotBlank() } ?: "1.0.10"

    private val client = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private val apiUrl =
        "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    fun checkForUpdate(): CompletableFuture<UpdateResult> =
        CompletableFuture.supplyAsync {
            try {
                val request = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "MYtube-PC-Updater")
                    .GET()
                    .build()

                val response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
                )

                if (response.statusCode() != 200) {
                    return@supplyAsync UpdateResult.Failed(
                        "GitHub returned HTTP ${response.statusCode()}"
                    )
                }

                val json = JSONObject(response.body())
                val version = json.getString("tag_name")
                    .removePrefix("v")

                if (compareVersions(version, CURRENT_VERSION) <= 0) {
                    return@supplyAsync UpdateResult.UpToDate
                }

                val assets = json.getJSONArray("assets")

                var exe: JSONObject? = null

                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.getString("name")

                    if (name.endsWith(".exe", ignoreCase = true)) {
                        exe = asset
                        break
                    }
                }

                val asset = exe
                    ?: return@supplyAsync UpdateResult.MissingExe

                val digest = asset.optString("digest", "")
                    .removePrefix("sha256:")
                    .takeIf { it.isNotBlank() }

                UpdateResult.Available(
                    AppRelease(
                        version = version,
                        downloadUrl = asset.getString("browser_download_url"),
                        fileName = asset.getString("name"),
                        sha256 = digest
                    )
                )

            } catch (e: Exception) {
                UpdateResult.Failed(
                    e.message ?: "Unable to check GitHub updates"
                )
            }
        }

    fun download(release: AppRelease): File {
        val directory = File(
            System.getProperty("user.home"),
            ".mytube-pc/updates"
        )

        directory.mkdirs()

        val destination = File(directory, release.fileName)

        val request = HttpRequest.newBuilder()
            .uri(URI.create(release.downloadUrl))
            .header("User-Agent", "MYtube-PC-Updater")
            .GET()
            .build()

        val response = client.send(
            request,
            HttpResponse.BodyHandlers.ofFile(destination.toPath())
        )

        if (response.statusCode() != 200) {
            destination.delete()
            error("Download failed: HTTP ${response.statusCode()}")
        }

        if (destination.length() == 0L) {
            destination.delete()
            error("Downloaded installer is empty")
        }

        release.sha256?.let { expected ->
            val actual = MessageDigest.getInstance("SHA-256")
                .digest(destination.readBytes())
                .joinToString("") { "%02x".format(it) }

            if (!actual.equals(expected, ignoreCase = true)) {
                destination.delete()
                error("SHA-256 verification failed")
            }
        }

        return destination
    }

    private fun compareVersions(a: String, b: String): Int {
        val left = a.substringBefore("-")
            .split(".").map { it.toIntOrNull() ?: 0 }

        val right = b.substringBefore("-")
            .split(".").map { it.toIntOrNull() ?: 0 }

        for (i in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrElse(i) { 0 }
            val y = right.getOrElse(i) { 0 }

            if (x != y) return x.compareTo(y)
        }

        return 0
    }
}
