#!/usr/bin/env node
// Full verification: compile, checkstyle and every unit test (~5000, ~12 min).
// Run it once after an upstream sync (scripts/fork/sync-upstream.mjs says when), not per change;
// per change the Stop hook runs scripts/fork/verify-changed.mjs.
// Prints progress every 250 tests and kills the run if no test finishes for STALL_MINUTES,
// naming the last finished test, so a hanging test fails loudly instead of running forever.
import { spawn, spawnSync } from "node:child_process";
import { createWriteStream, mkdirSync } from "node:fs";
import { join } from "node:path";
import { gradleCommand, repoRoot, testLine } from "./lib.mjs";
import { acquireLock } from "./lock.mjs";

const STALL_MINUTES = Number(process.env.STALL_MINUTES ?? 10);
const root = repoRoot();
// One Gradle test run per checkout at a time (see lock.mjs); a second run waits here.
mkdirSync(join(root, "build"), { recursive: true });
const releaseLock = acquireLock(join(root, "build", "gradle-tests.lock"), {
  onWait: (pid) => console.log(`waiting for the test run of process ${pid} to finish`),
});
process.on("exit", releaseLock);
const logDir = join(root, "build", "fork");
mkdirSync(logDir, { recursive: true });
const logPath = join(logDir, "verify-full.log");
const log = createWriteStream(logPath);

const args = [":client:compileJava", ":client:checkstyleMain", ":client:runUnitTests", "--console=plain"];
const { cmd, argv, shell } = gradleCommand(root, args);
console.log(`$ gradlew ${args.join(" ")}\nlog: ${logPath}`);
const started = Date.now();
const child = spawn(cmd, argv, { cwd: root, shell });

let passed = 0;
let skipped = 0;
const failed = [];
let lastTest = "(none yet)";
let lastProgress = Date.now();
let stalled = false;
let buf = "";

function onLine(line) {
  log.write(line + "\n");
  if (testLine("PASSED")(line)) passed++;
  else if (testLine("SKIPPED")(line)) skipped++;
  else if (testLine("FAILED")(line)) failed.push(line);
  else if (/^(BUILD|FAILURE:|> Task .* FAILED)/.test(line)) console.log(line);
  else return;
  if (line.includes(" > ")) {
    lastTest = line;
    lastProgress = Date.now();
    const done = passed + skipped + failed.length;
    if (done % 250 === 0) console.log(`${Math.round((Date.now() - started) / 1000)}s  ${done} tests, ${failed.length} failed`);
  }
}
const feed = (chunk) => {
  buf += chunk;
  const parts = buf.split(/\r?\n/);
  buf = parts.pop();
  parts.forEach(onLine);
};
child.stdout.on("data", feed);
child.stderr.on("data", feed);

const watchdog = setInterval(() => {
  if (passed + failed.length > 0 && Date.now() - lastProgress > STALL_MINUTES * 60_000) {
    stalled = true;
    console.error(`\nSTALLED: no test finished for ${STALL_MINUTES} min. Last finished: ${lastTest}`);
    if (process.platform === "win32") spawnSync("taskkill", ["/pid", String(child.pid), "/T", "/F"]);
    else child.kill("SIGKILL");
  }
}, 15_000);

child.on("close", (code) => {
  clearInterval(watchdog);
  if (buf) onLine(buf);
  log.end();
  const minutes = ((Date.now() - started) / 60_000).toFixed(1);
  console.log(`\n${passed + skipped + failed.length} tests: ${passed} passed, ${skipped} skipped, ${failed.length} failed (${minutes} min)`);
  failed.forEach((f) => console.log(`  ${f}`));
  const green = code === 0 && !stalled && failed.length === 0;
  console.log(green ? "verify-full: GREEN" : `verify-full: RED (see ${logPath})`);
  process.exit(green ? 0 : 1);
});
