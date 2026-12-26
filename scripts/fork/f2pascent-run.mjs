#!/usr/bin/env node
// Real-client test run for F2P Ascent. Only on the user's request, because the client logs in by
// itself and F2P Ascent acts in game:
//   MICROBOT_USER_ASKED=1 node scripts/fork/f2pascent-run.mjs [--minutes N]
// Builds and starts the client (gradlew :client:run, which compiles what changed), and writes
// build/f2pascent-runs/<time>/:
//   client.log  everything the client printed
//   events.log  the [F2PA] lines plus WARN/ERROR/Exception lines
//   summary.md  why the run stopped, the last plan, every step transition, runner state and
//               executor result, and each failure with the log lines around it
// Stops the client (the whole process tree) after N minutes (default 5), or at once on a runner
// FAILED event, a step without an executor (where the coded route ends), an [F2PA] error or a
// fatal exception. After a death the stop waits (at most 10 minutes) until F2P Ascent has picked up
// what was dropped; only a fatal exception, Ctrl+C or a client that exits by itself does not wait.
// Before the client is killed F2P Ascent ends the fight and logs out (at most 3 minutes): a player whose
// client is killed stays in the game for a while and can die there. To stop a run from outside, use
//   node scripts/fork/f2pa-stop.mjs
// and never kill this process.
import { spawn, spawnSync } from "node:child_process";
import { createWriteStream, existsSync, mkdirSync, rmSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";
import { buildSummary, createStopGate, GRAVE_WAIT_MS, isLoggedOut, isProblemLine, LOGOUT_WAIT_MS, parseArgs, parseEvent, refusal, runDirName, SAFE_STOP_FILE } from "./f2pa-events.mjs";
import { gradleCommand, repoRoot } from "./lib.mjs";

const EXIT_WAIT_MS = 20_000;

function killTree(pid) {
  if (process.platform === "win32") {
    const r = spawnSync("taskkill", ["/PID", String(pid), "/T", "/F"], { encoding: "utf8" });
    return r.status === 0 ? "killed" : `taskkill exit ${r.status}: ${(r.stderr || r.stdout).trim()}`;
  }
  try {
    process.kill(-pid, "SIGKILL");
    return "killed";
  } catch (e) {
    return `kill failed: ${e.message}`;
  }
}

function main() {
  const why = refusal(process.env);
  if (why) {
    console.error(why);
    process.exit(2);
  }
  const { minutes } = parseArgs(process.argv.slice(2));
  const root = repoRoot();
  const dir = join(root, "build", "f2pascent-runs", runDirName(new Date()));
  mkdirSync(dir, { recursive: true });
  const clientLog = createWriteStream(join(dir, "client.log"));
  const eventsLog = createWriteStream(join(dir, "events.log"));
  const lines = [];
  const stopFile = join(homedir(), ".runelite", SAFE_STOP_FILE);
  rmSync(stopFile, { force: true });
  const startedAt = new Date();

  // --no-daemon keeps the client JVM inside this process tree, so killing the tree stops it.
  const args = [":client:run", "--no-daemon", "--console=plain"];
  const { cmd, argv, shell } = gradleCommand(root, args);
  console.log(`$ gradlew ${args.join(" ")}\nrun folder: ${dir}\nstops after ${minutes} min or on the first failure`);
  const child = spawn(cmd, argv, { cwd: root, shell, detached: process.platform !== "win32" });

  let stoppedBecause = null;
  let timer = null;
  let graveTimer = null;
  const gate = createStopGate();
  let finished = false;
  let logoutTimer = null;
  /** Kills the client; only once the player is out of the game, or when it cannot log out any more. */
  const stop = (reason) => {
    if (stoppedBecause) return;
    stoppedBecause = reason;
    console.log(`\nstopping: ${reason}`);
    if (child.exitCode === null) console.log(`client process tree ${child.pid}: ${killTree(child.pid)}`);
    setTimeout(() => finish("no exit after the kill"), EXIT_WAIT_MS).unref();
  };
  const finish = (exit) => {
    if (finished) return;
    finished = true;
    clearTimeout(timer);
    clearTimeout(graveTimer);
    clearTimeout(logoutTimer);
    clearInterval(stopWatch);
    rmSync(stopFile, { force: true });
    const summary = buildSummary({ startedAt, endedAt: new Date(), stoppedBecause: `${stoppedBecause ?? "client exited"} (${exit})`, lines });
    writeFileSync(join(dir, "summary.md"), summary);
    clientLog.end();
    eventsLog.end();
    console.log(`\nsummary: ${join(dir, "summary.md")}`);
    process.exit(0);
  };

  let leaving = null;
  /** Has F2P Ascent log out, and stops when it has. */
  const leave = (reason) => {
    if (leaving || stoppedBecause) return;
    leaving = reason;
    console.log(`\nlogging out before stopping: ${reason}`);
    if (!existsSync(stopFile)) writeFileSync(stopFile, reason);
    logoutTimer = setTimeout(() => stop(`${reason} (NOT logged out after ${LOGOUT_WAIT_MS / 60_000} min)`), LOGOUT_WAIT_MS);
  };
  const stopWatch = setInterval(() => existsSync(stopFile) && leave("stop asked for"), 1000);

  /** Stops now, or holds the stop while a grave is still to be emptied. */
  const settle = (reason) => {
    if (reason) return /^(fatal|plugin did not start)/.test(reason) ? stop(reason) : leave(reason);
    if (!gate.held() || graveTimer || stoppedBecause) return;
    console.log(`\nwaiting for the grave before stopping: ${gate.held()}`);
    graveTimer = setTimeout(
      () => leave(`${gate.held()} (grave not settled after ${GRAVE_WAIT_MS / 60_000} min)`),
      GRAVE_WAIT_MS,
    );
  };

  const onLine = (line) => {
    lines.push(line);
    clientLog.write(line + "\n");
    const event = parseEvent(line);
    if (event || isProblemLine(line)) eventsLog.write(line + "\n");
    if (event) console.log(line.slice(line.indexOf("[F2PA]")));
    if (leaving && isLoggedOut(line)) return stop(`${leaving} (logged out)`);
    settle(gate.onLine(line));
  };
  let buf = "";
  const feed = (chunk) => {
    buf += chunk;
    const parts = buf.split(/\r?\n/);
    buf = parts.pop();
    parts.forEach(onLine);
  };
  child.stdout.on("data", feed);
  child.stderr.on("data", feed);
  child.on("close", (code) => {
    if (buf) onLine(buf);
    if (!stoppedBecause) stoppedBecause = `client exited by itself with code ${code}`;
    finish(`exit code ${code}`);
  });

  timer = setTimeout(() => settle(gate.request(`time limit of ${minutes} min reached`)), minutes * 60_000);
  process.on("SIGINT", () => stop("interrupted (Ctrl+C)"));
}

// Importing this file (as the harness test does) must never start anything.
if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href) main();
