const { app, BrowserWindow, ipcMain } = require("electron");
const https = require("https");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { spawn } = require("child_process");

const OWNER = "videshkarmakar-hue";
const REPO = "MYtube-PC";

const API_URL =
  `https://api.github.com/repos/${OWNER}/${REPO}/releases/latest`;

let mainWindow;
let updateInfo = null;
let downloading = false;

function send(channel, data = {}) {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send(channel, data);
  }
}

function getLatestRelease() {
  return new Promise((resolve, reject) => {
    const request = https.get(API_URL, {
      headers: {
        "User-Agent": "MYtube-PC-Updater",
        "Accept": "application/vnd.github+json"
      },
      timeout: 15000
    }, response => {
      let body = "";

      response.on("data", chunk => body += chunk);

      response.on("end", () => {
        if (response.statusCode !== 200) {
          return reject(
            new Error(`GitHub API error: ${response.statusCode}`)
          );
        }

        try {
          resolve(JSON.parse(body));
        } catch {
          reject(new Error("Invalid GitHub release response"));
        }
      });
    });

    request.on("error", reject);
    request.on("timeout", () => {
      request.destroy(new Error("GitHub request timed out"));
    });
  });
}

function compareVersions(remote, local) {
  const a = remote.split(".").map(Number);
  const b = local.split(".").map(Number);

  for (let i = 0; i < Math.max(a.length, b.length); i++) {
    const x = a[i] || 0;
    const y = b[i] || 0;

    if (x > y) return 1;
    if (x < y) return -1;
  }

  return 0;
}

async function checkForUpdates() {
  try {
    send("update-status", {
      status: "checking",
      message: "Checking for updates..."
    });

    const release = await getLatestRelease();

    if (release.draft || release.prerelease) {
      throw new Error("Latest release is not a stable release.");
    }

    const installer = (release.assets || []).find(asset =>
      /^[a-zA-Z0-9._ -]+\.exe$/i.test(asset.name) &&
      asset.name.toLowerCase().includes("setup")
    );

    if (!installer) {
      updateInfo = null;

      send("update-status", {
        status: "unavailable",
        message:
          "A new release exists, but it does not contain a direct Windows .exe installer. Please contact the developer."
      });

      return;
    }

    const remoteVersion = release.tag_name.replace(/^v/, "");
    const localVersion = app.getVersion();

    if (compareVersions(remoteVersion, localVersion) <= 0) {
      updateInfo = null;

      send("update-status", {
        status: "latest",
        version: localVersion,
        message: "Your application is up to date."
      });

      return;
    }

    updateInfo = {
      version: remoteVersion,
      name: release.name,
      installerName: installer.name,
      downloadUrl: installer.browser_download_url,
      size: installer.size,
      digest: installer.digest || null
    };

    send("update-status", {
      status: "available",
      version: remoteVersion,
      name: release.name,
      message: `Version ${remoteVersion} is available.`
    });

  } catch (error) {
    send("update-status", {
      status: "error",
      message: error.message
    });
  }
}

function downloadFromGitHub(url, destination, redirects = 0) {
  return new Promise((resolve, reject) => {
    if (redirects > 5) {
      return reject(new Error("Too many download redirects."));
    }

    const parsed = new URL(url);

    if (parsed.protocol !== "https:") {
      return reject(new Error("Insecure download URL rejected."));
    }

    const request = https.get(url, {
      headers: {
        "User-Agent": "MYtube-PC-Updater"
      }
    }, response => {

      if ([301, 302, 303, 307, 308].includes(response.statusCode)) {
        const location = response.headers.location;
        response.resume();

        if (!location) {
          return reject(new Error("Invalid download redirect."));
        }

        return downloadFromGitHub(
          new URL(location, url).toString(),
          destination,
          redirects + 1
        ).then(resolve).catch(reject);
      }

      if (response.statusCode !== 200) {
        response.resume();
        return reject(
          new Error(`Download failed: HTTP ${response.statusCode}`)
        );
      }

      const file = fs.createWriteStream(destination);
      const total = Number(response.headers["content-length"]) || 0;
      let received = 0;

      response.on("data", chunk => {
        received += chunk.length;

        send("update-progress", {
          percent: total ? Math.round(received / total * 100) : 0
        });
      });

      response.pipe(file);

      file.on("finish", () => {
        file.close(() => resolve(destination));
      });

      file.on("error", reject);
    });

    request.on("error", reject);
  });
}

async function verifyInstaller(filePath, info) {
  const stat = fs.statSync(filePath);

  if (stat.size === 0 || (info.size && stat.size !== info.size)) {
    fs.rmSync(filePath, { force: true });
    throw new Error("Downloaded installer size mismatch.");
  }

  if (info.digest) {
    const [algorithm, expected] = info.digest.split(":");

    if (algorithm !== "sha256") {
      fs.rmSync(filePath, { force: true });
      throw new Error("Unsupported installer checksum.");
    }

    const actual = await new Promise((resolveHash, rejectHash) => {
      const hash = crypto.createHash("sha256");
      const stream = fs.createReadStream(filePath);
      stream.on("data", chunk => hash.update(chunk));
      stream.on("error", rejectHash);
      stream.on("end", () => resolveHash(hash.digest("hex")));
    });

    if (actual.toLowerCase() !== expected.toLowerCase()) {
      fs.rmSync(filePath, { force: true });
      throw new Error("Installer checksum verification failed.");
    }
  }
}

async function installUpdate() {
  if (!updateInfo || downloading) return;

  downloading = true;

  try {
    send("update-status", {
      status: "downloading",
      message: "Downloading the latest update..."
    });

    const destination = path.join(
      app.getPath("temp"),
      `MYtube-PC-Setup-${updateInfo.version}.exe`
    );

    await downloadFromGitHub(updateInfo.downloadUrl, destination);
    await verifyInstaller(destination, updateInfo);

    const installerPath = destination;

    send("update-status", {
      status: "installing",
      message: "Installing the latest version..."
    });

    // Launch installer after the application exits.
    const child = spawn(
      "cmd.exe",
      [
        "/d",
        "/s",
        "/c",
        `timeout /t 2 /nobreak >nul & start "" "${installerPath}" /S`
      ],
      {
        detached: true,
        stdio: "ignore",
        windowsHide: true
      }
    );

    child.unref();

    app.quit();

  } catch (error) {
    downloading = false;

    send("update-status", {
      status: "error",
      message: error.message
    });
  }
}

function registerUpdater(window) {
  mainWindow = window;

  ipcMain.handle("check-updates", checkForUpdates);
  ipcMain.handle("install-update", installUpdate);

  // Check immediately on application launch.
  checkForUpdates();

  // Check periodically while the application remains open.
  setInterval(checkForUpdates, 15 * 60 * 1000);
}

module.exports = { registerUpdater };
