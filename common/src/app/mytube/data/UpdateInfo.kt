package app.mytube.data

/** A newer MYtube release on GitHub Releases: its version, its installer file, its SHA-256 file and what changed. */
data class UpdateInfo(
    val version: String,
    val downloadUrl: String?,
    val checksumUrl: String?,
    val releaseNotes: String,
)

/** What the update check found. */
sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    data class Available(val info: UpdateInfo) : UpdateResult
    data object InstallerUnavailable : UpdateResult
    data class Failed(val reason: String) : UpdateResult
}
