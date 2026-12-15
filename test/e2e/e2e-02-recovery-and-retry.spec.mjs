import { test, expect, _electron as electron } from "@playwright/test";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

async function launchIsolated(userDataDir, dataDir) {
  return electron.launch({
    args: [`--user-data-dir=${userDataDir}`, path.resolve(".")],
    env: {
      ...process.env,
      EISKUBRIX_DATA_DIR: dataDir,
    },
  });
}

const VALID_RECOVERED_EDN = `{:schema-version 1
 :columns [{:id "col-todo" :name "Todo" :order 0 :is-done false}
           {:id "col-doing" :name "Doing" :order 1 :is-done false}
           {:id "col-done" :name "Done" :order 2 :is-done true}]
 :labels []
 :tasks [{:id "tsk-rec-1"
          :title "Recovered Task"
          :description "Restored after manual EDN repair"
          :column-id "col-todo"
          :position 0
          :due-date nil
          :label-ids []
          :urgency 50
          :importance 50
          :custom-metric 50
          :created-at "2026-12-14T00:00:00.000Z"
          :updated-at "2026-12-14T00:00:00.000Z"}]
 :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}}`;

test("E2E-02: non-destructive corrupt EDN recovery (reload & backup-reset) and write I/O failure manual retry", async () => {
  const userDataDir = fs.mkdtempSync(
    path.join(os.tmpdir(), "eiskubrix-e2e02-userdata-"),
  );
  const dataDir = fs.mkdtempSync(
    path.join(os.tmpdir(), "eiskubrix-e2e02-data-"),
  );
  const dataFilePath = path.join(dataDir, "eiskubrix-data.edn");
  const corruptEdn = "{:schema-version 1 :columns [";

  let app = null;
  try {
    // (1) Launch with corrupt EDN -> non-destructive recovery-view -> repair on disk -> reload
    fs.writeFileSync(dataFilePath, corruptEdn, "utf8");
    app = await launchIsolated(userDataDir, dataDir);
    let window = await app.firstWindow();

    await expect(window.getByTestId("recovery-view")).toBeVisible();
    await expect(window.getByTestId("recovery-reason")).toBeVisible();
    await expect(window.getByTestId("recovery-path")).toContainText(
      "eiskubrix-data.edn",
    );
    await expect(window.getByTestId("btn-recovery-open-folder")).toBeVisible();
    await expect(window.getByTestId("btn-recovery-reload")).toBeVisible();
    await expect(window.getByTestId("btn-recovery-reset")).toBeVisible();

    // Original corrupt file must remain untouched
    expect(fs.readFileSync(dataFilePath, "utf8")).toBe(corruptEdn);
    expect(fs.readdirSync(dataDir).filter((f) => f.endsWith(".bak"))).toEqual(
      [],
    );

    // Repair file on disk and click Reload
    fs.writeFileSync(dataFilePath, VALID_RECOVERED_EDN, "utf8");
    await window.getByTestId("btn-recovery-reload").click();

    await expect(window.getByTestId("recovery-view")).toBeHidden();
    await expect(window.getByTestId("app-shell")).toBeVisible();
    await expect(window.getByTestId("task-row-tsk-rec-1")).toContainText(
      "Recovered Task",
    );

    await app.close();
    app = null;

    // (2) Launch again with corrupt EDN -> click "Backup and Reset" -> .corrupt.*.bak + 3 default columns
    fs.writeFileSync(dataFilePath, corruptEdn, "utf8");
    app = await launchIsolated(userDataDir, dataDir);
    window = await app.firstWindow();

    await expect(window.getByTestId("recovery-view")).toBeVisible();
    await window.getByTestId("btn-recovery-reset").click();

    await expect(window.getByTestId("recovery-view")).toBeHidden();
    await expect(window.getByTestId("app-shell")).toBeVisible();
    await expect(window.getByTestId("zero-state")).toBeVisible();

    const bakFiles = fs
      .readdirSync(dataDir)
      .filter((f) => f.includes(".corrupt.") && f.endsWith(".bak"));
    expect(bakFiles.length).toBe(1);
    expect(fs.readFileSync(path.join(dataDir, bakFiles[0]), "utf8")).toBe(
      corruptEdn,
    );

    await window.getByTestId("nav-kanban").click();
    await expect(window.getByTestId("kanban-col-col-todo")).toBeVisible();
    await expect(window.getByTestId("kanban-col-col-doing")).toBeVisible();
    await expect(window.getByTestId("kanban-col-col-done")).toBeVisible();

    await app.close();
    app = null;

    // (3) Induce OS write I/O error by replacing eiskubrix-data.edn with a directory -> save-error-banner -> retry
    fs.rmSync(dataFilePath, { recursive: true, force: true });
    app = await launchIsolated(userDataDir, dataDir);
    window = await app.firstWindow();

    await expect(window.getByTestId("app-shell")).toBeVisible();
    await expect(window.getByTestId("zero-state")).toBeVisible();

    // Create a directory at eiskubrix-data.edn so atomic rename fails with OS I/O error
    fs.rmSync(dataFilePath, { recursive: true, force: true });
    fs.mkdirSync(dataFilePath);

    await window.getByTestId("btn-zero-new-task").click();
    await window.getByTestId("input-task-title").fill("Retry Preserved Task");
    await window.getByTestId("btn-task-submit").click();

    // Task must stay in-memory while save-error-banner is shown
    await expect(window.getByTestId("save-error-banner")).toBeVisible();
    await expect(window.getByTestId("btn-retry-save")).toBeVisible();
    await expect(window.getByTestId("btn-open-folder-banner")).toBeVisible();
    await expect(
      window.locator('[data-testid^="task-row-"]', {
        hasText: "Retry Preserved Task",
      }),
    ).toBeVisible();

    // Remove blocking directory and click Retry
    fs.rmSync(dataFilePath, { recursive: true, force: true });
    await window.getByTestId("btn-retry-save").click();

    await expect(window.getByTestId("save-error-banner")).toBeHidden();
    expect(fs.existsSync(dataFilePath)).toBe(true);
    expect(fs.statSync(dataFilePath).isFile()).toBe(true);

    // Relaunch to verify persisted task survives restart
    await app.close();
    app = await launchIsolated(userDataDir, dataDir);
    window = await app.firstWindow();

    await expect(
      window.locator('[data-testid^="task-row-"]', {
        hasText: "Retry Preserved Task",
      }),
    ).toBeVisible();

    await app.close();
    app = null;

    // (4) Load-time OS I/O error: replace eiskubrix-data.edn with a directory -> E_STORAGE_IO, NO reset button, NO false seed
    fs.rmSync(dataFilePath, { recursive: true, force: true });
    fs.mkdirSync(dataFilePath);
    app = await launchIsolated(userDataDir, dataDir);
    window = await app.firstWindow();

    await expect(window.getByTestId("recovery-view")).toBeVisible();
    await expect(window.getByTestId("recovery-reason")).toContainText(
      "E_STORAGE_IO",
    );
    await expect(window.getByTestId("btn-recovery-open-folder")).toBeVisible();
    await expect(window.getByTestId("btn-recovery-reload")).toBeVisible();
    await expect(window.getByTestId("btn-recovery-reset")).toHaveCount(0);
    await expect(window.getByTestId("app-shell")).toHaveCount(0);
    await expect(window.getByTestId("zero-state")).toHaveCount(0);

    // Replace directory with valid EDN file and click Reload -> workspace restored
    fs.rmSync(dataFilePath, { recursive: true, force: true });
    fs.writeFileSync(dataFilePath, VALID_RECOVERED_EDN, "utf8");
    await window.getByTestId("btn-recovery-reload").click();

    await expect(window.getByTestId("recovery-view")).toBeHidden();
    await expect(window.getByTestId("app-shell")).toBeVisible();
    await expect(window.getByTestId("task-row-tsk-rec-1")).toContainText(
      "Recovered Task",
    );
  } finally {
    if (app) {
      await app.close();
    }
    fs.rmSync(userDataDir, { recursive: true, force: true });
    fs.rmSync(dataDir, { recursive: true, force: true });
  }
});
