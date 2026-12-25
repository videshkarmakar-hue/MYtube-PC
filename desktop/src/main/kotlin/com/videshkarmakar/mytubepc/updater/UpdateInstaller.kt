package com.videshkarmakar.mytubepc.updater

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/**
 * Makes a Windows in-app update apply to *this* installation instead of looping:
 *
 * 1. Checks that the downloaded installer's own version equals the release version.
 *    If they differ, it stops the update and records the attempt, because installing
 *    such an installer can never make the app report the offered version.
 * 2. Writes a small pending marker (target version) before installing.
 * 3. Starts a detached PowerShell helper that waits for this process to exit, then runs
 *    the .exe silently with the exact install folder of the running app, waits for the
 *    installed version to change, removes the marker only when it did, and relaunches.
 *
 * If the installer failed to replace this folder, [pendingTarget] reports the target on the
 * next start so the app opens normally instead of forcing the same download again.
 */
object UpdateInstaller {

    private const val PENDING_FILE = "update-pending.txt"
    private const val HELPER_FILE = "install-update.ps1"

    fun markerFile(): File = File(
        System.getProperty("user.home"),
        ".mytube-pc/updates/$PENDING_FILE"
    )

    /** The version of an update that was launched but is not installed here yet, or null. */
    fun pendingTarget(installedVersion: String): String? {
        val marker = markerFile()
        if (!marker.isFile) return null
        val target = runCatching { marker.readText(StandardCharsets.UTF_8).trim() }.getOrNull()
        if (target.isNullOrEmpty()) { marker.delete(); return null }
        val current = normalize(installedVersion)
        val wanted = normalize(target)
        if (compare(current, wanted) >= 0) {
            // The new version is actually running now: the update applied cleanly.
            marker.delete()
            return null
        }
        return wanted
    }

    fun clearPending() = markerFile().delete()

    /** Never returns on success: starts the detached installer helper, then exits this JVM. */
    fun installAndExit(installer: File, targetVersion: String, currentPid: Long) {
        require(installer.isFile && installer.name.endsWith(".exe", ignoreCase = true)) {
            "Installer file does not exist or is not an .exe"
        }

        val wanted = normalize(targetVersion)
        val marker = markerFile()
        Files.createDirectories(marker.parentFile.toPath())

        // Stop the update loop: the release tag and the installer's own version must match.
        val installerVersion = readProductVersion(installer)?.let { versionPrefix(it) }
        if (!installerVersion.isNullOrEmpty() && wanted.isNotEmpty() && installerVersion != wanted) {
            marker.writeText(wanted, StandardCharsets.UTF_8)
            throw IllegalStateException(
                "The downloaded installer is version $installerVersion, but the release is version $wanted. " +
                    "The update was stopped to prevent an update loop. Please try again later."
            )
        }

        val appPath = File(
            ProcessHandle.current().info().command().orElseThrow {
                IllegalStateException("Cannot locate the running application executable")
            }
        ).absoluteFile
        val installDir = appPath.parentFile

        marker.writeText(wanted, StandardCharsets.UTF_8)

        // Copy the installer to a stable name so the helper can always find it.
        val staged = File(marker.parentFile, "MYtube-PC-Update.exe")
        Files.copy(installer.toPath(), staged.toPath(), StandardCopyOption.REPLACE_EXISTING)

        val script = File(marker.parentFile, HELPER_FILE)
        val scriptText = UpdateInstaller::class.java
            .getResourceAsStream("/install-update.ps1")
            ?.use { it.readBytes().toString(StandardCharsets.UTF_8) }
            ?: error("Missing install-update.ps1 resource")
        script.writeText(scriptText, StandardCharsets.UTF_8)

        ProcessBuilder(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
            "-File", script.absolutePath,
            "-ParentPid", currentPid.toString(),
            "-Installer", staged.absolutePath,
            "-AppPath", appPath.absolutePath,
            "-InstallDir", installDir.absolutePath,
            "-Target", wanted,
            "-Marker", marker.absolutePath,
        ).start()

        // The helper waits for this PID to exit before touching any files.
        kotlin.system.exitProcess(0)
    }

    /** Reads the ProductVersion resource that Inno Setup writes into the setup .exe. */
    private fun readProductVersion(installer: File): String? = runCatching {
        val escaped = installer.absolutePath.replace("'", "''")
        val process = ProcessBuilder(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
            "(Get-Item -LiteralPath '$escaped').VersionInfo.ProductVersion"
        ).redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        val finished = process.waitFor(15, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            null
        } else {
            text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun versionPrefix(value: String): String? =
        Regex("\\d+(\\.\\d+)*").find(value)?.value

    private fun normalize(value: String): String =
        value.trim().removePrefix("v").trim()

    private fun compare(a: String, b: String): Int {
        fun parts(v: String) = normalize(v).split(".").map { it.toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }
}
