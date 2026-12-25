const updateScreen = document.getElementById("mandatory-update");
const updateMessage = document.getElementById("update-message");
const updateVersion = document.getElementById("update-version");
const updateButton = document.getElementById("update-now");
const progressContainer =
  document.getElementById("update-progress-container");
const progressBar = document.getElementById("update-progress");
const progressText = document.getElementById("update-percent");

let mandatoryUpdate = false;

window.appUpdater.onStatus(data => {
  switch (data.status) {

    case "checking":
      updateMessage.textContent = data.message;
      break;

    case "latest":
      mandatoryUpdate = false;
      updateScreen.style.display = "none";
      break;

    case "available":
      mandatoryUpdate = true;
      updateScreen.style.display = "flex";
      updateVersion.textContent = "Version " + data.version;
      updateMessage.textContent = data.message;
      updateButton.hidden = false;
      updateButton.disabled = false;
      updateButton.textContent = "Download & Install Update";
      break;

    case "downloading":
      mandatoryUpdate = true;
      updateScreen.style.display = "flex";
      updateButton.disabled = true;
      updateButton.textContent = "Downloading...";
      progressContainer.hidden = false;
      updateMessage.textContent = data.message;
      break;

    case "installing":
      updateButton.disabled = true;
      updateButton.textContent = "Installing...";
      updateMessage.textContent = data.message;
      break;

    case "unavailable":
      mandatoryUpdate = true;
      updateScreen.style.display = "flex";
      updateMessage.textContent = data.message;
      updateButton.hidden = true;
      break;

    case "error":
      updateScreen.style.display = mandatoryUpdate ? "flex" : "none";
      updateMessage.textContent = data.message;
      updateButton.disabled = false;
      updateButton.textContent = "Retry Update";
      break;
  }
});

window.appUpdater.onProgress(data => {
  progressContainer.hidden = false;
  progressBar.value = data.percent;
  progressText.textContent = data.percent + "%";
});

updateButton.addEventListener("click", async () => {
  updateButton.disabled = true;
  updateButton.textContent = "Preparing Update...";

  try {
    await window.appUpdater.install();
  } catch (error) {
    updateButton.disabled = false;
    updateButton.textContent = "Retry Update";
    updateMessage.textContent = error.message;
  }
});

// Recheck after renderer listeners are registered.
window.appUpdater.check();
