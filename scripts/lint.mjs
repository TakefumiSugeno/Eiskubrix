import { spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";

const jsFiles = ["playwright.config.mjs"].filter((f) => fs.existsSync(f));
for (const dir of ["src", "scripts", "test"]) {
  if (!fs.existsSync(dir)) continue;
  for (const entry of fs.readdirSync(dir, {
    recursive: true,
    withFileTypes: true,
  })) {
    if (entry.isFile() && /\.(cjs|mjs|js)$/.test(entry.name)) {
      jsFiles.push(path.join(entry.parentPath || entry.path, entry.name));
    }
  }
}

for (const file of jsFiles) {
  const res = spawnSync(process.execPath, ["--check", file], {
    stdio: "inherit",
  });
  if (res.error) {
    console.error(`Lint spawn error (${file}):`, res.error.message);
    process.exit(1);
  }
  if (res.status !== 0) process.exit(res.status ?? 1);
}

const shadowCli = path.resolve("node_modules/shadow-cljs/cli/dist.js");
for (const args of [
  [shadowCli, "compile", "main", "test"],
  [shadowCli, "release", "renderer"],
]) {
  const res = spawnSync(process.execPath, args, { encoding: "utf8" });
  process.stdout.write(res.stdout || "");
  process.stderr.write(res.stderr || "");
  if (res.error) {
    console.error("Lint shadow-cljs spawn error:", res.error.message);
    process.exit(1);
  }
  if (res.status !== 0) process.exit(res.status ?? 1);
  if (/------ WARNING #\d+/.test(`${res.stdout || ""}\n${res.stderr || ""}`)) {
    console.error("Lint failed: shadow-cljs emitted compiler warning(s).");
    process.exit(1);
  }
}

console.log(
  `Lint passed: ${jsFiles.length} JS/CJS/MJS file(s) OK, ClojureScript 0 warnings.`,
);
