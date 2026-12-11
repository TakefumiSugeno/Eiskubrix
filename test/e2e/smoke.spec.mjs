import { test, expect, _electron as electron } from "@playwright/test";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

test("Electron smoke launch verifies real contextBridge IPC and Tailwind CSS", async () => {
  const userDataDir = fs.mkdtempSync(
    path.join(os.tmpdir(), "eiskubrix-smoke-"),
  );
  const app = await electron.launch({
    args: [`--user-data-dir=${userDataDir}`, path.resolve(".")],
  });
  try {
    const window = await app.firstWindow();
    await expect(window.locator("h1")).toHaveText("Eiskubrix");
    await expect(window.locator("#ipc-status")).toHaveText("IPC OK: Eiskubrix");

    const bgColor = await window.evaluate(
      () => getComputedStyle(document.body).backgroundColor,
    );
    expect(bgColor).toBe("rgb(9, 9, 11)");
  } finally {
    await app.close();
    fs.rmSync(userDataDir, { recursive: true, force: true });
  }
});
