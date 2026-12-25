package com.videshkarmakar.mytubepc.updater

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration

data class AppRelease(
    val version: String,
    val downloadUrl: String?,
    val assetName: String?,
    val releaseNotes: String
)

sealed class UpdateState {
    data object Checking : UpdateState()
    data object UpToDate : UpdateState()
    data class Available(val release: AppRelease) : UpdateState()
    data object Downloading : UpdateState()
    data object Installing : UpdateState()
    data class DownloadUnavailable(val version: String) : UpdateState()
    data class Failed(val message: String) : UpdateState()
}

class GitHubUpdateManager(
    private val currentVersion: String
) {
    companion object {
        private const val API_URL =
            "https://api.github.com/repos/videshkarmakar-hue/MYtube-PC/releases/latest"

        private const val USER_AGENT = "MYtube-PC-Updater"

        // -Dmytube.update.api=… overrides the endpoint (local/mock release feed for testing; unset in production)
        fun apiUrl(): String =
            System.getProperty("mytube.update.api")?.takeIf { it.isNotBlank() } ?: API_URL

        fun hasApiOverride(): Boolean =
            !System.getProperty("mytube.update.api").isNullOrBlank()
    }

    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(30))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private var lastTarget: String? = null

    suspend fun checkForUpdate(): UpdateState =
        withContext(Dispatchers.IO) {
            try {
                // If the last installer did not replace this installation, say so once instead
                // of re-downloading the same .exe on every start (the update loop).
                val pending = UpdateInstaller.pendingTarget(currentVersion)
                if (pending != null) {
                    return@withContext UpdateState.Failed(
                        "The update to v$pending didn't replace this installation. " +
                        "Open Settings → App Update → Check again to retry, or run the installer from your downloads."
                    )
                }
                val request = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl()))
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", USER_AGENT)
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build()

                val response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
                )

                if (response.statusCode() != 200) {
                    return@withContext UpdateState.Failed(
                        "GitHub request failed: HTTP ${response.statusCode()}"
                    )
                }

                val json = JsonParser.parseString(response.body())
                    .asJsonObject

                if (json.get("draft")?.asBoolean == true ||
                    json.get("prerelease")?.asBoolean == true
                ) {
                    return@withContext UpdateState.Failed(
                        "Latest release is not a stable release."
                    )
                }

                val version = json.get("tag_name")
                    ?.asString
                    ?: return@withContext UpdateState.Failed(
                        "Release version is missing."
                    )

                if (compareVersions(version, currentVersion) <= 0) {
                    return@withContext UpdateState.UpToDate
                }

                val assets = json.getAsJsonArray("assets")

                val exe = assets.firstOrNull {
                    val name = it.asJsonObject
                        .get("name").asString
                    name.endsWith(".exe", ignoreCase = true)
                }?.asJsonObject

                if (exe == null) {
                    return@withContext UpdateState.DownloadUnavailable(
                        version
                    )
                }

                val url = exe.get("browser_download_url").asString
                val name = exe.get("name").asString

                if (!hasApiOverride() && !url.startsWith(
                        "https://github.com/videshkarmakar-hue/MYtube-PC/releases/download/"
                    )
                ) {
                    return@withContext UpdateState.Failed(
                        "Untrusted download URL."
                    )
                }

                lastTarget = version
                UpdateState.Available(
                    AppRelease(
                        version = version,
                        downloadUrl = url,
                        assetName = name,
                        releaseNotes = json.get("body")
                            ?.takeIf { !it.isJsonNull }
                            ?.asString ?: ""
                    )
                )

            } catch (e: Exception) {
                UpdateState.Failed(
                    e.message ?: "Unable to check for updates."
                )
            }
        }

    suspend fun downloadUpdate(
        release: AppRelease,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {

        val url = release.downloadUrl
            ?: throw IllegalStateException("EXE download unavailable.")

        val safeName = release.assetName
            ?.takeIf { it.endsWith(".exe", ignoreCase = true) }
            ?: throw IllegalStateException("Invalid EXE asset.")

        val directory = File(
            System.getProperty("user.home"),
            ".mytube-pc/updates"
        )

        directory.mkdirs()

        val destination = File(directory, safeName)
        val temporary = File(directory, "$safeName.part")

        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("User-Agent", USER_AGENT)
            .timeout(Duration.ofMinutes(15))
            .GET()
            .build()

        val response = client.send(
            request,
            HttpResponse.BodyHandlers.ofInputStream()
        )

        if (response.statusCode() != 200) {
            response.body().close()
            throw IllegalStateException(
                "Download failed: HTTP ${response.statusCode()}"
            )
        }

        response.body().use { input ->
            temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                val total = response.headers()
                    .firstValueAsLong("Content-Length")
                    .orElse(-1L)

                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break

                    output.write(buffer, 0, count)
                    downloaded += count

                    if (total > 0) {
                        onProgress(
                            ((downloaded * 100) / total)
                                .toInt().coerceIn(0, 100)
                        )
                    }
                }
            }
        }

        if (!temporary.exists() || temporary.length() == 0L) {
            temporary.delete()
            throw IllegalStateException("Downloaded EXE is empty.")
        }

        Files.move(
            temporary.toPath(),
            destination.toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )

        destination
    }

    fun installUpdate(installer: File) {
        // Detached helper waits for this app to exit, then installs into THIS install folder
        // and relaunches it; never returns.
        UpdateInstaller.installAndExit(
            installer,
            lastTarget ?: currentVersion,
            ProcessHandle.current().pid(),
        )
    }

    private fun compareVersions(
        remote: String,
        local: String
    ): Int {
        fun parts(value: String) =
            value.trim()
                .removePrefix("v")
                .split(".")
                .map {
                    it.takeWhile { char -> char.isDigit() }
                        .toIntOrNull() ?: 0
                }

        val a = parts(remote)
        val b = parts(local)

        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }

            if (x != y) return x.compareTo(y)
        }

        return 0
    }
}
