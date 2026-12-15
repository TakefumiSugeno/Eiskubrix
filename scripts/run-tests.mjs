import { spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";

const resultsDir = path.resolve("test/TestResults");
const nodeJunitPath = path.join(resultsDir, "node-junit.xml");

function normalizeNodeJunit(xmlPath) {
  if (!fs.existsSync(xmlPath)) return;
  const raw = fs.readFileSync(xmlPath, "utf8");
  if (/<testsuite\b[^>]*\btests=/.test(raw)) return;
  const cases = (raw.match(/<testcase\b/g) || []).length;
  const failures = (raw.match(/<failure\b/g) || []).length;
  const errors = (raw.match(/<error\b/g) || []).length;
  const skipped = (raw.match(/<skipped\b/g) || []).length;
  const inner = raw
    .replace(/^<\?xml[^>]*\?>\s*/i, "")
    .replace(/^<testsuites[^>]*>\s*/i, "")
    .replace(/\s*<\/testsuites>\s*$/i, "");
  const normalized =
    `<?xml version="1.0" encoding="UTF-8"?>\n<testsuites>\n` +
    `  <testsuite name="eiskubrix-node" tests="${cases}" failures="${failures}" errors="${errors}" skipped="${skipped}">\n` +
    `${inner}\n  </testsuite>\n</testsuites>\n`;
  fs.writeFileSync(xmlPath, normalized, "utf8");
}

function listTrackedSourceFiles() {
  const excluded = new Set([
    path.normalize("src/main/eiskubrix/main/core.cljs"),
    path.normalize("src/renderer/eiskubrix/renderer/core.cljs"),
  ]);
  const files = [];
  for (const dir of ["src/shared", "src/main", "src/renderer", "src/preload"]) {
    if (!fs.existsSync(dir)) continue;
    for (const entry of fs.readdirSync(dir, {
      recursive: true,
      withFileTypes: true,
    })) {
      if (!entry.isFile() || !/\.(cljs|cjs|mjs|js)$/.test(entry.name)) continue;
      const rel = path.normalize(
        path.join(entry.parentPath || entry.path, entry.name),
      );
      if (!excluded.has(rel)) files.push(rel);
    }
  }
  return files;
}

function checkAllSourcesCoveredInLcov() {
  const lcovPath = path.join(resultsDir, "coverage/lcov.info");
  if (!fs.existsSync(lcovPath)) return true;
  const lcov = fs.readFileSync(lcovPath, "utf8").replace(/\\/g, "/");
  const missing = [];
  for (const rel of listTrackedSourceFiles()) {
    const suffix = rel
      .replace(/\\/g, "/")
      .replace(/^src\/(?:shared|main|renderer)\//, "");
    if (!lcov.includes(suffix)) missing.push(rel);
  }
  if (missing.length > 0) {
    console.error(
      `Coverage check failed: unloaded source file(s) missing from lcov.info:\n  - ${missing.join("\n  - ")}`,
    );
    return false;
  }
  return true;
}

if (process.argv.includes("--exec")) {
  fs.mkdirSync(resultsDir, { recursive: true });
  let exitCode = 0;
  const cljsBundle = path.resolve("dist/test/tests.js");
  if (!fs.existsSync(cljsBundle)) {
    console.error("Missing dist/test/tests.js. Run pnpm run test:compile.");
    process.exit(1);
  }
  const cljsRes = spawnSync(process.execPath, [cljsBundle], {
    stdio: "inherit",
  });
  if (cljsRes.error) {
    console.error("CLJS test runner spawn error:", cljsRes.error.message);
    exitCode = 1;
  } else if (cljsRes.status !== 0) {
    exitCode = 1;
  }

  const nodeTests = ["test/unit", "test/integration"].flatMap((dir) =>
    fs.existsSync(dir)
      ? fs
          .readdirSync(dir, { recursive: true, withFileTypes: true })
          .filter((e) => e.isFile() && /\.test\.(cjs|mjs|js)$/.test(e.name))
          .map((e) => path.join(e.parentPath || e.path, e.name))
      : [],
  );

  if (nodeTests.length > 0) {
    const nodeRes = spawnSync(
      process.execPath,
      [
        "--test",
        "--test-reporter=spec",
        "--test-reporter-destination=stdout",
        "--test-reporter=junit",
        `--test-reporter-destination=${nodeJunitPath}`,
        ...nodeTests,
      ],
      { stdio: "inherit" },
    );
    normalizeNodeJunit(nodeJunitPath);
    if (nodeRes.error) {
      console.error("Node test runner spawn error:", nodeRes.error.message);
      exitCode = 1;
    } else if (nodeRes.status !== 0) {
      exitCode = 1;
    }
  } else if (fs.existsSync(nodeJunitPath)) {
    fs.rmSync(nodeJunitPath, { force: true });
  }
  process.exit(exitCode);
}

fs.mkdirSync(resultsDir, { recursive: true });
const res = spawnSync(
  process.execPath,
  [
    path.resolve("node_modules/c8/bin/c8.js"),
    "--all=false",
    "--reporter=text",
    "--reporter=lcov",
    "--reporter=cobertura",
    "--reports-dir=test/TestResults/coverage",
    "--include=dist/test/out/cljs-runtime/eiskubrix.{shared,main,renderer}.*.js",
    "--include=**/eiskubrix/{shared,main,renderer}/**",
    "--include=src/preload/**",
    "--exclude=**/eiskubrix.{main,renderer}.core.js",
    "--exclude=**/eiskubrix/{main,renderer}/core.cljs",
    "--exclude=**/*_test.*",
    "--exclude=**/test_runner.*",
    process.execPath,
    path.resolve("scripts/run-tests.mjs"),
    "--exec",
  ],
  { stdio: "inherit" },
);

if (res.error) {
  console.error("c8 spawn error:", res.error.message);
  process.exit(1);
}
if (res.status !== 0) process.exit(res.status ?? 1);
if (!checkAllSourcesCoveredInLcov()) process.exit(1);
