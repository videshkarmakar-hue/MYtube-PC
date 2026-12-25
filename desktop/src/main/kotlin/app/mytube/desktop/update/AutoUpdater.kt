package app.mytube.desktop.update

import app.mytube.data.UpdateConfig
import app.mytube.data.UpdateInfo
import app.mytube.data.UpdateResult
import com.google.gson.JsonParser
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Duration

/** Windows: the update check against GitHub Releases and the download of the release's .exe installer. */
object AutoUpdater {
    // -Dmytube.update.api=… overrides the endpoint (local/mock release feed for testing; unset in production)
    private fun apiUrl(): String =
        System.getProperty("mytube.update.api")?.takeIf { it.isNotBlank() } ?: UpdateConfig.RELEASE_API

    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(20))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()


    fun check(installedVersion: String): UpdateResult {
        return try {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl()))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MYtube-PC-Updater")
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build()

            val response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
            )

            if (response.statusCode() != 200) {
                return UpdateResult.Failed(
                    "GitHub returned HTTP ${response.statusCode()}"
                )
            }

            val release = JsonParser.parseString(response.body())
                .asJsonObject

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
            UpdateResult.Failed(e.message ?: "Update check failed")
        }
    }

    fun download(
        info: UpdateInfo,
        destination: Path,
        progress: (Long, Long) -> Unit
    ): Path {
        val url = info.downloadUrl
            ?: error("Direct EXE download is unavailable")

        Files.createDirectories(destination.parent)

        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("User-Agent", "MYtube-PC-Updater")
            .timeout(Duration.ofMinutes(30))
            .GET()
            .build()

        val response = client.send(
            request,
            HttpResponse.BodyHandlers.ofInputStream()
        )

        if (response.statusCode() != 200) {
            response.body().close()
            error("Download failed: HTTP ${response.statusCode()}")
        }

        response.body().use { input ->
            Files.newOutputStream(destination).use { output ->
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
                    progress(downloaded, total)
                }
            }
        }

        require(Files.size(destination) > 0) {
            "Downloaded installer is empty"
        }

        return destination
    }

    /** the release's SHA-256 file, as text (one line: the hash, then the file name) */
    fun fetchChecksum(url: String): String {
        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("User-Agent", "MYtube-PC-Updater")
            .timeout(Duration.ofSeconds(30))
            .GET()
            .build()

        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) {
            error("Checksum download failed: HTTP ${response.statusCode()}")
        }
        return response.body()
    }

    fun verifySha256(file: Path, expected: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val actual = Files.newInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") {
                "%02x".format(it)
            }
        }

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
