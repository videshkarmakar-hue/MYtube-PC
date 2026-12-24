package com.videshkarmakar.mytube.updater

import java.io.File

object WindowsUpdateInstaller {

    fun installAndRestart(installer: File) {
        require(System.getProperty("os.name")
            .startsWith("Windows", ignoreCase = true)) {
            "Windows installer required"
        }

        require(installer.exists() && installer.isFile) {
            "Installer does not exist"
        }

        val currentPid = ProcessHandle.current().pid()

        val appPath = ProcessHandle.current()
            .info()
            .command()
            .orElseThrow {
                IllegalStateException("Cannot locate application executable")
            }

        val script = File(
            installer.parentFile,
            "install-mytube-update.ps1"
        )

        script.writeText(
            """
            param(
                [int]${'$'}ParentPid,
                [string]${'$'}Installer,
                [string]${'$'}AppPath
            )

            try {
                Wait-Process -Id ${'$'}ParentPid -ErrorAction SilentlyContinue

                if (!(Test-Path -LiteralPath ${'$'}Installer)) {
                    throw "Installer not found"
                }

                # Change /S if your installer uses different silent arguments.
                ${'$'}process = Start-Process `
                    -FilePath ${'$'}Installer `
                    -ArgumentList "/S" `
                    -Wait `
                    -PassThru

                if (${'$'}process.ExitCode -ne 0) {
                    throw "Installer exited with code ${'$'}(${'$'}process.ExitCode)"
                }

                if (Test-Path -LiteralPath ${'$'}AppPath) {
                    Start-Process -FilePath ${'$'}AppPath
                }
            }
            catch {
                Add-Content `
                    -Path "${'$'}env:LOCALAPPDATA\MYtube-PC-update.log" `
                    -Value ${'$'}_.Exception.Message
            }
            """.trimIndent()
        )

        ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-ExecutionPolicy", "Bypass",
            "-File", script.absolutePath,
            "-ParentPid", currentPid.toString(),
            "-Installer", installer.absolutePath,
            "-AppPath", appPath
        ).start()

        // The helper waits for this application to exit.
        kotlin.system.exitProcess(0)
    }
}
