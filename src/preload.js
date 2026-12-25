const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("appUpdater", {
  check: () => ipcRenderer.invoke("check-updates"),

  install: () => ipcRenderer.invoke("install-update"),

  onStatus: callback => {
    ipcRenderer.on("update-status", (_, data) => callback(data));
  },

  onProgress: callback => {
    ipcRenderer.on("update-progress", (_, data) => callback(data));
  }
});
