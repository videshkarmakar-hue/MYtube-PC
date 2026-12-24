package app.mytube.data

/** In-app updates: the GitHub releases of the MYtube PC repository, where the .exe installer is published. */
object UpdateConfig {
    const val OWNER = "videshkarmakar-hue"
    const val REPOSITORY = "MYtube-PC"

    const val RELEASE_API =
        "https://api.github.com/repos/$OWNER/$REPOSITORY/releases/latest"

    const val CHECK_INTERVAL_HOURS = 6L
    // not required: an update is offered (and lives in Settings → App Update), never forced over watching
    const val REQUIRE_UPDATE = false
    const val ALLOW_SKIP = false
    const val ALLOW_GITHUB_REDIRECT = false

    const val INSTALLER_EXTENSION = ".exe"
}
