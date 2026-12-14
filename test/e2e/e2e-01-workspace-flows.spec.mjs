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

test("E2E-01: first launch zero-state, labels, task list/filters/toggle, kanban D&D/buttons/columns, and restart persistence", async () => {
  const userDataDir = fs.mkdtempSync(
    path.join(os.tmpdir(), "eiskubrix-e2e01-userdata-"),
  );
  const dataDir = fs.mkdtempSync(
    path.join(os.tmpdir(), "eiskubrix-e2e01-data-"),
  );

  let app = await launchIsolated(userDataDir, dataDir);
  try {
    let window = await app.firstWindow();

    // 1. First launch (ENOENT): Tailwind Obsidian background + Zero-State
    await expect(window.getByTestId("app-shell")).toBeVisible();
    const bgColor = await window.evaluate(
      () => getComputedStyle(document.body).backgroundColor,
    );
    expect(bgColor).toBe("rgb(9, 9, 11)");
    await expect(window.getByTestId("list-view")).toBeVisible();
    await expect(window.getByTestId("zero-state")).toBeVisible();
    await expect(window.getByTestId("btn-zero-new-task")).toBeVisible();
    await expect(window.getByTestId("sidebar-labels-empty")).toBeVisible();

    // 2. Navigate to Labels view -> verify zero-state, create labels, and test edit + delete integrity
    await window.getByTestId("nav-labels").click();
    await expect(window.getByTestId("labels-view")).toBeVisible();
    await expect(window.getByTestId("labels-zero-state")).toBeVisible();

    await window.getByTestId("input-label-name").fill("Urgent");
    await window.getByTestId("input-label-color").fill("#f43f5e");
    await window.getByTestId("btn-label-submit").click();
    await expect(window.getByTestId("labels-zero-state")).toBeHidden();
    await expect(window.getByTestId("sidebar-labels-empty")).toBeHidden();

    await window.getByTestId("input-label-name").fill("UI");
    await window.getByTestId("input-label-color").fill("#38bdf8");
    await window.getByTestId("btn-label-submit").click();

    await window.getByTestId("input-label-name").fill("TempLabel");
    await window.getByTestId("input-label-color").fill("#a78bfa");
    await window.getByTestId("btn-label-submit").click();

    // Edit TempLabel -> EditedTemp
    const tempLabelItem = window.locator('[data-testid^="label-item-"]', {
      hasText: "TempLabel",
    });
    await tempLabelItem.locator('[data-testid^="btn-label-edit-"]').click();
    await window.getByTestId("input-label-name").fill("EditedTemp");
    await window.getByTestId("input-label-color").fill("#22d3ee");
    await window.getByTestId("btn-label-submit").click();
    await expect(
      window.locator('[data-testid^="label-item-"]', {
        hasText: "EditedTemp",
      }),
    ).toBeVisible();

    await expect(
      window.locator('[data-testid^="label-item-"]', { hasText: "Urgent" }),
    ).toBeVisible();
    await expect(
      window.locator('[data-testid^="label-item-"]', { hasText: "UI" }),
    ).toBeVisible();
    await expect(window.getByTestId("sidebar-labels")).toContainText("Urgent");
    await expect(window.getByTestId("sidebar-labels")).toContainText("UI");

    // 3. Navigate back to List view -> create tasks, edit/delete task, test label filter + deletion integrity
    await window.getByTestId("nav-list").click();
    await window.getByTestId("btn-zero-new-task").click();
    await expect(window.getByTestId("task-modal")).toBeVisible();

    await window.getByTestId("input-task-title").fill("Build Obsidian Shell");
    await window
      .getByTestId("input-task-desc")
      .fill("Implement list and kanban");
    await expect(window.getByTestId("input-task-due")).toHaveAttribute(
      "type",
      "date",
    );
    await window.getByTestId("input-task-due").fill("2026-12-24");
    await window.getByTestId("input-task-urgency").fill("90");
    await window.getByTestId("input-task-importance").fill("85");
    await window.getByTestId("input-task-custom").fill("70");
    await window
      .locator('[data-testid^="toggle-task-label-"]', { hasText: "Urgent" })
      .click();
    await window
      .locator('[data-testid^="toggle-task-label-"]', { hasText: "UI" })
      .click();
    await window
      .locator('[data-testid^="toggle-task-label-"]', {
        hasText: "EditedTemp",
      })
      .click();
    await window.getByTestId("btn-task-submit").click();

    const taskRow1 = window.locator('[data-testid^="task-row-"]', {
      hasText: "Build Obsidian Shell",
    });
    await expect(taskRow1).toBeVisible();
    await expect(taskRow1).toContainText("EditedTemp");
    await expect(
      taskRow1.locator('[data-testid^="task-created-at-"]'),
    ).toHaveText(/\d{4}-\d{2}-\d{2} \d{2}:\d{2}/);

    // Create a temporary task, edit it, and delete it
    await window.getByTestId("btn-new-task").click();
    await window.getByTestId("input-task-title").fill("Transient Task");
    await window.getByTestId("btn-task-submit").click();
    const transientRow = window.locator('[data-testid^="task-row-"]', {
      hasText: "Transient Task",
    });
    await expect(transientRow).toBeVisible();
    await transientRow.locator('[data-testid^="task-edit-"]').click();
    await expect(window.getByTestId("task-modal-created-at")).toHaveText(
      /\d{4}-\d{2}-\d{2} \d{2}:\d{2}/,
    );
    await expect(window.getByTestId("task-modal-updated-at")).toHaveText(
      /\d{4}-\d{2}-\d{2} \d{2}:\d{2}/,
    );
    await window.getByTestId("input-task-title").fill("Transient Edited");
    await window.getByTestId("btn-task-submit").click();
    const transientEditedRow = window.locator('[data-testid^="task-row-"]', {
      hasText: "Transient Edited",
    });
    await expect(transientEditedRow).toBeVisible();
    await transientEditedRow.locator('[data-testid^="task-delete-"]').click();
    await expect(window.getByTestId("delete-task-modal")).toBeVisible();
    await window.getByTestId("btn-confirm-delete-task").click();
    await expect(transientEditedRow).toHaveCount(0);

    // Select EditedTemp in active list filter, then delete EditedTemp in Labels view -> verify retract + filter cleanup
    await window
      .locator('[data-testid^="filter-label-"]', { hasText: "EditedTemp" })
      .click();
    await expect(taskRow1).toBeVisible();

    await window.getByTestId("nav-labels").click();
    const editedTempItem = window.locator('[data-testid^="label-item-"]', {
      hasText: "EditedTemp",
    });
    await editedTempItem.locator('[data-testid^="btn-label-delete-"]').click();
    await expect(window.getByTestId("delete-label-modal")).toBeVisible();
    await window.getByTestId("btn-confirm-delete-label").click();
    await expect(editedTempItem).toHaveCount(0);

    await window.getByTestId("nav-list").click();
    await expect(taskRow1).toBeVisible();
    await expect(taskRow1).not.toContainText("EditedTemp");

    // Filter 0-match -> click btn-reset-filters and verify tasks reappear
    await window.getByTestId("filter-keyword").fill("nonexistent-xyz");
    await expect(window.getByTestId("filter-empty-state")).toBeVisible();
    await window.getByTestId("btn-reset-filters").click();
    await expect(window.getByTestId("filter-empty-state")).toBeHidden();
    await expect(taskRow1).toBeVisible();

    // Filter out new task -> create -> hidden-creation notice -> clear filter
    await window.getByTestId("filter-keyword").fill("nonexistent-xyz");
    await window.getByTestId("btn-new-task").click();
    await window.getByTestId("input-task-title").fill("Verify Persistence");
    await window.getByTestId("btn-task-submit").click();
    await expect(window.getByTestId("hidden-created-notice")).toBeVisible();
    await window.getByTestId("btn-clear-hidden-filter").click();

    const taskRow2 = window.locator('[data-testid^="task-row-"]', {
      hasText: "Verify Persistence",
    });
    await expect(taskRow2).toBeVisible();

    // Toggle completion on taskRow2 (moves to Done)
    await taskRow2.locator('[data-testid^="task-toggle-"]').click();

    // 4. Navigate to Kanban view -> verify column add-task preselects Doing, test real HTML5 D&D + directional buttons + column ops
    await window.getByTestId("nav-kanban").click();
    await expect(window.getByTestId("kanban-view")).toBeVisible();

    await window.getByTestId("btn-kanban-add-task-col-doing").click();
    await expect(window.getByTestId("task-modal")).toBeVisible();
    await expect(window.getByTestId("select-task-column")).toHaveValue(
      "col-doing",
    );
    await window.getByTestId("btn-task-cancel").click();
    await expect(window.getByTestId("task-modal")).toBeHidden();

    const todoCol = window.getByTestId("kanban-col-col-todo");
    const doingDropzone = window.getByTestId("kanban-col-dropzone-col-doing");
    const card1 = window.locator('[data-testid^="kanban-card-"]', {
      hasText: "Build Obsidian Shell",
    });
    await expect(todoCol).toContainText("Build Obsidian Shell");

    // Real HTML5 Drag and Drop from Todo to Doing
    await card1.dragTo(doingDropzone);
    const doingCol = window.getByTestId("kanban-col-col-doing");
    await expect(doingCol).toContainText("Build Obsidian Shell");

    // Directional move button: move card1 right from Doing -> Done
    const card1InDoing = doingCol.locator('[data-testid^="kanban-card-"]', {
      hasText: "Build Obsidian Shell",
    });
    await card1InDoing.locator('[data-testid^="btn-card-right-"]').click();
    const doneCol = window.getByTestId("kanban-col-col-done");
    await expect(doneCol).toContainText("Build Obsidian Shell");

    // Directional move button: move card1 up within Done (above Verify Persistence)
    const card1InDone = doneCol.locator('[data-testid^="kanban-card-"]', {
      hasText: "Build Obsidian Shell",
    });
    await card1InDone.locator('[data-testid^="btn-card-up-"]').click();

    // Column add, rename, reorder, and delete with task migration
    await window.getByTestId("btn-add-column").click();
    await expect(window.getByTestId("column-modal")).toBeVisible();
    await window.getByTestId("input-col-name").fill("Review");
    await window.getByTestId("btn-col-submit").click();

    const reviewCol = window.locator(
      '[data-testid^="kanban-col-"]:not([data-testid^="kanban-col-dropzone-"])',
      { hasText: "Review" },
    );
    await expect(reviewCol).toBeVisible();

    // Rename Review -> QA
    await reviewCol.locator('[data-testid^="btn-col-edit-"]').click();
    await window.getByTestId("input-col-name").fill("QA");
    await window.getByTestId("btn-col-submit").click();

    const qaCol = window.locator(
      '[data-testid^="kanban-col-"]:not([data-testid^="kanban-col-dropzone-"])',
      { hasText: "QA" },
    );
    await expect(qaCol).toBeVisible();

    // Reorder QA left
    await qaCol.locator('[data-testid^="btn-col-left-"]').click();

    // Delete Done column and migrate its 2 tasks to QA
    await doneCol.locator('[data-testid^="btn-col-delete-"]').click();
    await expect(window.getByTestId("delete-col-modal")).toBeVisible();
    await window
      .getByTestId("select-migrate-col")
      .selectOption({ label: "QA" });
    await window.getByTestId("btn-confirm-delete-col").click();

    await expect(doneCol).toHaveCount(0);
    await expect(qaCol).toContainText("Build Obsidian Shell");
    await expect(qaCol).toContainText("Verify Persistence");

    // Verify order inside QA before restart: Build Obsidian Shell before Verify Persistence
    const qaCardsBefore = await qaCol
      .locator('[data-testid^="kanban-card-"]')
      .allTextContents();
    expect(qaCardsBefore.length).toBe(2);
    expect(qaCardsBefore[0]).toContain("Build Obsidian Shell");
    expect(qaCardsBefore[1]).toContain("Verify Persistence");

    // Ensure disk persistence settled before closing Electron
    await expect(window.getByTestId("save-status")).toContainText(
      "Offline • Saved",
    );

    // 5. Close Electron and relaunch with same EISKUBRIX_DATA_DIR -> verify full restoration
    await app.close();
    app = await launchIsolated(userDataDir, dataDir);
    window = await app.firstWindow();

    await expect(window.getByTestId("app-shell")).toBeVisible();
    await expect(window.getByTestId("sidebar-labels")).toContainText("Urgent");
    await expect(window.getByTestId("sidebar-labels")).toContainText("UI");

    // Verify restored task attributes (due date, coordinates, label badges) in List view
    const restoredTaskRow1 = window.locator('[data-testid^="task-row-"]', {
      hasText: "Build Obsidian Shell",
    });
    await expect(restoredTaskRow1).toBeVisible();
    await expect(restoredTaskRow1).toContainText("2026-12-24");
    await expect(restoredTaskRow1).toContainText("U 90");
    await expect(restoredTaskRow1).toContainText("I 85");
    await expect(restoredTaskRow1).toContainText("Z 70");
    await expect(restoredTaskRow1).toContainText("Urgent");
    await expect(restoredTaskRow1).toContainText("UI");

    await window.getByTestId("nav-kanban").click();
    const restoredCols = window.locator(
      '[data-testid^="kanban-col-"]:not([data-testid^="kanban-col-dropzone-"])',
    );
    await expect(restoredCols).toHaveCount(3);

    const restoredQaCol = window.locator(
      '[data-testid^="kanban-col-"]:not([data-testid^="kanban-col-dropzone-"])',
      { hasText: "QA" },
    );
    await expect(restoredQaCol).toBeVisible();
    const qaCardsAfter = await restoredQaCol
      .locator('[data-testid^="kanban-card-"]')
      .allTextContents();
    expect(qaCardsAfter.length).toBe(2);
    expect(qaCardsAfter[0]).toContain("Build Obsidian Shell");
    expect(qaCardsAfter[0]).toContain("2026-12-24");
    expect(qaCardsAfter[0]).toContain("90/85/70");
    expect(qaCardsAfter[1]).toContain("Verify Persistence");

    // 6. Verify last remaining column protection guard (deterministic single expectation)
    await window
      .getByTestId("kanban-col-col-todo")
      .locator('[data-testid^="btn-col-delete-"]')
      .click();
    await window.getByTestId("btn-confirm-delete-col").click();

    await window
      .getByTestId("kanban-col-col-doing")
      .locator('[data-testid^="btn-col-delete-"]')
      .click();
    await window.getByTestId("btn-confirm-delete-col").click();

    await expect(restoredCols).toHaveCount(1);
    await restoredQaCol.locator('[data-testid^="btn-col-delete-"]').click();
    await expect(window.getByTestId("delete-col-modal")).toBeVisible();
    await window.getByTestId("btn-confirm-delete-col").click();
    await expect(window.getByTestId("delete-col-error")).toBeVisible();
    await expect(restoredCols).toHaveCount(1);
  } finally {
    await app.close();
    fs.rmSync(userDataDir, { recursive: true, force: true });
    fs.rmSync(dataDir, { recursive: true, force: true });
  }
});
