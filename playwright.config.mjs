import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./test/e2e",
  outputDir: "./test/TestResults/playwright-artifacts",
  timeout: 30000,
  workers: 1,
  reporter: [
    ["list"],
    ["junit", { outputFile: "test/TestResults/e2e-junit.xml" }],
  ],
});
