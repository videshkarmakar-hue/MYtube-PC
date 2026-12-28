package com.videshkarmakar.mytubepc.updater

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.resumeWithException

data class AppRelease(
    val version: String,
    val downloadUrl: String?,
    val assetName: String?,
    val releaseNotes: String,
    val sha256: String? = null,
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

        private const val USER_AGENT = UpdaterHttp.USER_AGENT

        // -Dmytube.update.api=… overrides the endpoint (local/mock release feed for testing; unset in production)
        fun apiUrl(): String =
            System.getProperty("mytube.update.api")?.takeIf { it.isNotBlank() } ?: API_URL

        fun hasApiOverride(): Boolean =
            !System.getProperty("mytube.update.api").isNullOrBlank()
    }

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

                val json = JsonParser.parseString(fetchLatestRelease())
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

                // GitHub publishes the asset's SHA-256 ("sha256:<hex>") with the release; it is
                // used to verify the finished download (and to reject a corrupted .part file).
                val digest = exe.get("digest")
                    ?.takeIf { !it.isJsonNull }
                    ?.asString
                    ?.let { UpdateDownloader.validSha256(it) }

                lastTarget = version
                UpdateState.Available(
                    AppRelease(
                        version = version,
                        downloadUrl = url,
                        assetName = name,
                        releaseNotes = json.get("body")
                            ?.takeIf { !it.isJsonNull }
                            ?.asString ?: "",
                        sha256 = digest,
                    )
                )

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(
                    UpdaterHttp.friendlyMessage(e)
                )
            }
        }

    /**
     * Fetches the release JSON. Runs asynchronously so the 15 s startup timeout can cancel the
     * HTTP call (a blocking call would keep the splash up until the socket timeout). Retries once
     * after a fresh DNS probe and new connection, for a momentarily dead GitHub address.
     */
    private suspend fun fetchLatestRelease(): String {
        var lastError: IOException? = null
        for (attempt in 1..2) {
            UpdaterHttp.resetConnections()
            try {
                return fetchLatestReleaseOnce()
            } catch (e: ApiHttpException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                if (attempt < 2) delay(400)
            }
        }
        throw lastError ?: IOException("Unable to check for updates.")
    }

    private class ApiHttpException(val status: Int) : IOException("GitHub request failed: HTTP $status")

    private suspend fun fetchLatestReleaseOnce(): String = suspendCancellableCoroutine { cont ->
        val request = Request.Builder()
            .url(apiUrl())
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", USER_AGENT)
            .build()
        val call = UpdaterHttp.client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { r ->
                    try {
                        val code = r.code
                        if (code != 200) {
                            if (cont.isActive) cont.resumeWithException(ApiHttpException(code))
                        } else {
                            val body = r.body.string()
                            if (cont.isActive) cont.resumeWith(Result.success(body))
                        }
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                }
            }
        })
    }

    /**
     * Downloads (or resumes) the release installer. [onProgress] gets the bytes written so far and
     * the full size (-1 when the server doesn't say). Cancelling the coroutine stops the HTTP call
     * at once and leaves the `.part` file behind, so Resume (or a later start) continues from it.
     *
     * Transient failures (unreachable CDN address, dropped or stalled connection, partial file out
     * of date, checksum mismatch) are retried automatically, resuming from the bytes already saved.
     */
    suspend fun downloadUpdate(
        release: AppRelease,
        onProgress: (done: Long, total: Long) -> Unit
    ): File {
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
        val expectedSha = UpdateDownloader.validSha256(release.sha256)

        // Already downloaded and verified in an earlier run? Reuse it instead of fetching it again.
        if (destination.isFile && destination.length() > 0 && expectedSha != null &&
            UpdateDownloader.sha256(destination).equals(expectedSha, ignoreCase = true)
        ) {
            onProgress(destination.length(), destination.length())
            currentCoroutineContext().ensureActive()
            return destination
        }
        if (destination.isFile) destination.delete()

        runInterruptible(Dispatchers.IO) {
            UpdateDownloader.download(url, temporary, expectedSha, onProgress)
        }

        currentCoroutineContext().ensureActive()

        Files.move(
            temporary.toPath(),
            destination.toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )

        return destination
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
