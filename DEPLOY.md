# MYtube PC - Deploy

## Local Windows build

Need JDK 21 and WiX 3.14 (for the `.exe` installer).

```bash
JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-21.0.12.101-hotspot" \
  ./gradlew --no-daemon :desktop:packageReleaseExe
```

The installer lands in `desktop/build/compose/binaries/main/exe/`.

## GitHub release (recommended)

Use the manual workflow `.github/workflows/clean-release.yml`:

1. Open the repo on GitHub → Actions → "MYtube PC - Clean Build & GitHub Release".
2. Click "Run workflow".
3. Set `version` (for example `3.0.2`) and `release_notes`.
4. Run it.

It builds a fresh installer, writes `SHA256SUMS.txt`, and creates the release with tag `v<version>`.

## Auto-push (optional)

Run `auto-push.bat` (or `./auto-push.ps1`) on Windows. It stages all changes every 10 seconds, commits them with a timestamp, and pushes to `main`.

## In-app updates

The desktop app checks `https://api.github.com/repos/videshkarmakar-hue/MYtube-PC/releases/latest` on start and every 6 hours. A release must have an asset ending in `.exe` (one with "setup" in the name is preferred) to show the update dialog. The hash is checked when the release also has `MYtube-PC.exe.sha256`.
