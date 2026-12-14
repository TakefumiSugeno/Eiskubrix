"use strict";

const { test } = require("node:test");
const assert = require("node:assert/strict");
const Module = require("node:module");
const path = require("node:path");

const preloadPath = path.resolve(__dirname, "../../src/preload/index.cjs");

function loadPreloadWithMock(mockElectron) {
  const originalLoad = Module._load;
  delete require.cache[preloadPath];
  Module._load = function (request, parent, isMain) {
    if (request === "electron") return mockElectron;
    return originalLoad.apply(this, arguments);
  };
  try {
    return require(preloadPath);
  } finally {
    Module._load = originalLoad;
    delete require.cache[preloadPath];
  }
}

test("preload exposes eiskubrixApi wired to ipcRenderer and routes all 5 channels with payloads", async () => {
  const exposed = {};
  const calls = [];
  loadPreloadWithMock({
    contextBridge: {
      exposeInMainWorld(key, api) {
        exposed[key] = api;
      },
    },
    ipcRenderer: {
      invoke: async (channel, payload) => {
        calls.push([channel, payload]);
        return { ok: true, channel, payload };
      },
    },
  });

  const api = exposed.eiskubrixApi;
  assert.equal(typeof api, "object");
  assert.deepEqual(await api.ping(), {
    ok: true,
    channel: "app:ping",
    payload: undefined,
  });
  assert.deepEqual(await api.loadWorkspace(), {
    ok: true,
    channel: "workspace:load",
    payload: {},
  });
  assert.deepEqual(await api.saveWorkspace({ revision: 1, edn: "{}" }), {
    ok: true,
    channel: "workspace:save",
    payload: { revision: 1, edn: "{}" },
  });
  assert.deepEqual(await api.resetWorkspace({ reason: "corrupt" }), {
    ok: true,
    channel: "workspace:reset",
    payload: { reason: "corrupt" },
  });
  assert.deepEqual(await api.openDataFolder(), {
    ok: true,
    channel: "app:open-data-folder",
    payload: {},
  });

  assert.deepEqual(calls, [
    ["app:ping", undefined],
    ["workspace:load", {}],
    ["workspace:save", { revision: 1, edn: "{}" }],
    ["workspace:reset", { reason: "corrupt" }],
    ["app:open-data-folder", {}],
  ]);
});

test("createApi rejects invalid ipcRenderer and invalid non-object payloads", () => {
  const { createApi } = loadPreloadWithMock({
    contextBridge: null,
    ipcRenderer: null,
  });
  assert.throws(() => createApi(null), TypeError);
  assert.throws(() => createApi({}), TypeError);

  const api = createApi({ invoke: async () => ({ ok: true }) });
  assert.throws(() => api.saveWorkspace(null), TypeError);
  assert.throws(() => api.resetWorkspace("bad"), TypeError);
  assert.throws(() => api.saveWorkspace([]), TypeError);
  assert.throws(() => api.saveWorkspace(new Date()), TypeError);
  assert.throws(() => api.resetWorkspace(new Map()), TypeError);
});

test("saveWorkspace and resetWorkspace normalize undefined payload to empty object", async () => {
  const calls = [];
  const { createApi } = loadPreloadWithMock({
    contextBridge: null,
    ipcRenderer: null,
  });
  const api = createApi({
    invoke: async (channel, payload) => {
      calls.push([channel, payload]);
      return { ok: true };
    },
  });
  await api.saveWorkspace();
  await api.resetWorkspace(undefined);
  assert.deepEqual(calls, [
    ["workspace:save", {}],
    ["workspace:reset", {}],
  ]);
});

test("preload throws explicit error under Electron when contextBridge is unavailable", () => {
  const origElectron = process.versions.electron;
  const origErr = console.error;
  const logs = [];
  Object.defineProperty(process.versions, "electron", {
    value: "35.0.0",
    configurable: true,
  });
  console.error = (msg) => logs.push(msg);
  try {
    assert.throws(
      () => loadPreloadWithMock({ contextBridge: null, ipcRenderer: null }),
      /Preload initialization failed/,
    );
    assert.equal(logs.length, 1);
    assert.match(logs[0], /preload-init-error/);
  } finally {
    console.error = origErr;
    if (origElectron === undefined) {
      delete process.versions.electron;
    } else {
      Object.defineProperty(process.versions, "electron", {
        value: origElectron,
        configurable: true,
      });
    }
  }
});

test("saveWorkspace and resetWorkspace accept null-prototype plain objects (Object.create(null))", async () => {
  const calls = [];
  const { createApi } = loadPreloadWithMock({
    contextBridge: null,
    ipcRenderer: null,
  });
  const api = createApi({
    invoke: async (channel, payload) => {
      calls.push([channel, payload]);
      return { ok: true };
    },
  });

  const savePayload = Object.assign(Object.create(null), {
    revision: 7,
    edn: "{}",
  });
  const resetPayload = Object.assign(Object.create(null), {
    reason: "incompatible",
  });

  await api.saveWorkspace(savePayload);
  await api.resetWorkspace(resetPayload);

  assert.equal(calls.length, 2);
  assert.equal(calls[0][0], "workspace:save");
  assert.equal(calls[0][1], savePayload);
  assert.equal(calls[1][0], "workspace:reset");
  assert.equal(calls[1][1], resetPayload);
});

test("preload throws explicit error under Electron when contextBridge is present but ipcRenderer is missing", () => {
  const origElectron = process.versions.electron;
  const origErr = console.error;
  const logs = [];
  Object.defineProperty(process.versions, "electron", {
    value: "35.0.0",
    configurable: true,
  });
  console.error = (msg) => logs.push(msg);
  try {
    assert.throws(
      () =>
        loadPreloadWithMock({
          contextBridge: { exposeInMainWorld() {} },
          ipcRenderer: null,
        }),
      /Preload initialization failed/,
    );
    assert.equal(logs.length, 1);
    assert.match(logs[0], /preload-init-error/);
  } finally {
    console.error = origErr;
    if (origElectron === undefined) {
      delete process.versions.electron;
    } else {
      Object.defineProperty(process.versions, "electron", {
        value: origElectron,
        configurable: true,
      });
    }
  }
});
