#!/usr/bin/env node
// Stops a running F2P Ascent test run the safe way: F2P Ascent ends its fight and logs out, then the
// harness closes the client. Waits until that is done.
//   node scripts/fork/f2pa-stop.mjs
// Killing the harness instead leaves the player in the game without a client (a death on 2026-12-26).
import { existsSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { LOGOUT_WAIT_MS, SAFE_STOP_FILE } from "./f2pa-events.mjs";

const file = join(homedir(), ".runelite", SAFE_STOP_FILE);
const deadline = Date.now() + LOGOUT_WAIT_MS + 30_000;
writeFileSync(file, "asked for by f2pa-stop");
// The harness removes the file once the client is gone.
while (existsSync(file) && Date.now() < deadline) await new Promise((r) => setTimeout(r, 500));
console.log(existsSync(file) ? "no answer: is a run active?" : "stopped: see the run's summary.md for how");
process.exit(existsSync(file) ? 1 : 0);
