package app.mytube.desktop.update

import app.mytube.data.UpdateConfig
import app.mytube.data.UpdateInfo
import app.mytube.data.UpdateResult
import com.google.gson.JsonParser
import com.videshkarmakar.mytubepc.updater.UpdateDownloader
import com.videshkarmakar.mytubepc.updater.UpdaterHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/** Windows: the update check against GitHub Releases and the download of the release's .exe installer. */
object AutoUpdater {
    // -Dmytube.update.api=… overrides the endpoint (local/mock release feed for testing; unset in production)
    private fun apiUrl(): String =
        System.getProperty("mytube.update.api")?.takeIf { it.isNotBlank() } ?: UpdateConfig.RELEASE_API

    // Shares the updater's DNS probing, connection pool and retry setup; the short call timeout
    // applies to the small metadata requests (release JSON, checksum), not to the installer download.
    private val http: OkHttpClient by lazy {
        UpdaterHttp.client.newBuilder()
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun check(installedVersion: String): UpdateResult {
        return try {
            var body = ""
            var lastError: Exception? = null
            for (attempt in 1..2) {
                try {
                    UpdaterHttp.resetConnections()
                    val request = Request.Builder()
                        .url(apiUrl())
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", UpdaterHttp.USER_AGENT)
                        .get()
                        .build()
                    body = http.newCall(request).execute().use { response ->
                        if (response.code != 200) {
                            return UpdateResult.Failed("GitHub returned HTTP ${response.code}")
                        }
                        response.body.string()
                    }
                    lastError = null
                    break
                } catch (e: Exception) {
                    lastError = e
                    if (attempt == 1) Thread.sleep(400)
                }
            }
            if (lastError != null) throw lastError!!

            val release = JsonParser.parseString(body).asJsonObject

            if (release.get("draft").asBoolean ||
                release.get("prerelease").asBoolean
            ) {
                return UpdateResult.UpToDate
            }

            val version = release.get("tag_name").asString
                .removePrefix("v")
                .trim()

            if (compareVersions(version, installedVersion.removePrefix("v").trim()) <= 0) {
                return UpdateResult.UpToDate
            }

            val assets = release.getAsJsonArray("assets")

            val installer = assets.firstOrNull {
                it.asJsonObject.get("name").asString
                    .endsWith(UpdateConfig.INSTALLER_EXTENSION, ignoreCase = true)
            }

            if (installer == null) {
                return UpdateResult.InstallerUnavailable
            }

            val asset = installer.asJsonObject

            val checksum = assets.firstOrNull {
                it.asJsonObject.get("name").asString
                    .equals("MYtube-PC.exe.sha256", true)
            }

            UpdateResult.Available(
                UpdateInfo(
                    version = version,
                    downloadUrl = asset.get("browser_download_url").asString,
                    checksumUrl = checksum?.asJsonObject
                        ?.get("browser_download_url")?.asString,
                    releaseNotes = release.get("body")?.asString.orEmpty()
                )
            )
        } catch (e: Exception) {
            UpdateResult.Failed(UpdaterHttp.friendlyMessage(e))
        }
    }

    /**
     * Downloads the installer: resumable, retrying transient failures, and verified against the
     * release's SHA-256 file when the release has one. Run it on an interruptible IO thread
     * (`runInterruptible`) so cancelling the coroutine stops the HTTP call at once.
     */
    fun download(
        info: UpdateInfo,
        destination: Path,
        progress: (Long, Long) -> Unit
    ): Path {
        val url = info.downloadUrl
            ?: error("Direct EXE download is unavailable")

        Files.createDirectories(destination.parent)

        val expected = info.checksumUrl?.let { checksumUrl ->
            UpdateDownloader.validSha256(fetchChecksum(checksumUrl).trim().substringBefore(" "))
        }

        val temporary = destination.resolveSibling(destination.fileName.toString() + ".part").toFile()
        UpdateDownloader.download(url, temporary, expected, progress)
        Files.move(temporary.toPath(), destination, StandardCopyOption.REPLACE_EXISTING)

        return destination
    }

    /** the release's SHA-256 file, as text (one line: the hash, then the file name) */
    fun fetchChecksum(url: String): String {
        var lastError: Exception? = null
        for (attempt in 1..2) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", UpdaterHttp.USER_AGENT)
                    .get()
                    .build()
                return http.newCall(request).execute().use { response ->
                    if (response.code != 200) {
                        error("Checksum download failed: HTTP ${response.code}")
                    }
                    response.body.string()
                }
            } catch (e: Exception) {
                lastError = e
                if (attempt == 1) Thread.sleep(400)
            }
        }
        throw lastError ?: IllegalStateException("Checksum download failed.")
    }

    fun verifySha256(file: Path, expected: String): Boolean {
        val actual = UpdateDownloader.sha256(file.toFile())
        return actual.equals(expected.trim().substringBefore(" "), true)
    }

    private fun compareVersions(a: String, b: String): Int {
        val left = a.split(".").map { it.toIntOrNull() ?: 0 }
        val right = b.split(".").map { it.toIntOrNull() ?: 0 }

        for (i in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrElse(i) { 0 }
            val y = right.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
