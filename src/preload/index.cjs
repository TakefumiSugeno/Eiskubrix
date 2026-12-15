"use strict";

const { contextBridge, ipcRenderer } = require("electron");

function assertPlainObject(payload, methodName) {
  if (payload === undefined) {
    return {};
  }
  if (payload === null || typeof payload !== "object") {
    throw new TypeError(`${methodName} expects a plain object payload`);
  }
  const proto = Object.getPrototypeOf(payload);
  if (proto !== Object.prototype && proto !== null) {
    throw new TypeError(`${methodName} expects a plain object payload`);
  }
  return payload;
}

function createApi(ipc) {
  if (!ipc || typeof ipc.invoke !== "function") {
    throw new TypeError("Valid ipcRenderer with invoke() is required");
  }
  return {
    ping: () => ipc.invoke("app:ping"),
    loadWorkspace: () => ipc.invoke("workspace:load", {}),
    saveWorkspace: (payload) =>
      ipc.invoke("workspace:save", assertPlainObject(payload, "saveWorkspace")),
    resetWorkspace: (payload) =>
      ipc.invoke(
        "workspace:reset",
        assertPlainObject(payload, "resetWorkspace"),
      ),
    openDataFolder: () => ipc.invoke("app:open-data-folder", {}),
  };
}

if (
  contextBridge &&
  typeof contextBridge.exposeInMainWorld === "function" &&
  ipcRenderer &&
  typeof ipcRenderer.invoke === "function"
) {
  contextBridge.exposeInMainWorld("eiskubrixApi", createApi(ipcRenderer));
} else if (process && process.versions && process.versions.electron) {
  const msg =
    "Preload initialization failed: contextBridge or ipcRenderer unavailable";
  console.error(JSON.stringify({ event: "preload-init-error", message: msg }));
  throw new Error(msg);
}

module.exports = { createApi };
