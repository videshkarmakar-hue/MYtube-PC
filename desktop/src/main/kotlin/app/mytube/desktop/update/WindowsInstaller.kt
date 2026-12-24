package app.mytube.desktop.update

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Stages the downloaded installer into the user's folder, starts it after a moment, and exits the app. */
object WindowsInstaller {
    fun installAndRestart(installer: Path) {
        require(System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
            "Windows installer required"
        }
        require(Files.isRegularFile(installer)) {
            "Installer file not found"
        }
        require(installer.fileName.toString().endsWith(".exe", ignoreCase = true)) {
            "Invalid installer format"
        }

        val staged = Path.of(
            System.getenv("LOCALAPPDATA"),
            "MYtube-PC",
            "Updates",
            "MYtube-PC-Update.exe"
        )

        Files.createDirectories(staged.parent)

        Files.copy(
            installer,
            staged,
            StandardCopyOption.REPLACE_EXISTING
        )

        val script = staged.parent.resolve("install-update.cmd")

        val command = """
            @echo off
            timeout /t 2 /nobreak >nul
            start "" "%~dp0MYtube-PC-Update.exe"
            del "%~f0"
        """.trimIndent()

        Files.writeString(script, command)

        ProcessBuilder(
            "cmd.exe", "/c", "start", "",
            script.toAbsolutePath().toString()
        ).start()

        // Exit the application so the installer can replace its files.
        kotlin.system.exitProcess(0)
    }
}
