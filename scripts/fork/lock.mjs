// One Gradle test run at a time. Two runs of :client:runUnitTests in one checkout fight over
// build/test-results/.../output.bin on Windows ("Unable to delete directory"), so the second run
// reports 0 tests. This happened three times on 2026-12-15 (Stop hook vs. a verifier agent).
// acquireLock waits for the other run instead.
import { openSync, closeSync, readFileSync, unlinkSync, writeSync } from "node:fs";

const sleepSync = (ms) => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);

export function processAlive(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (e) {
    return e.code === "EPERM";
  }
}

function holder(path) {
  try {
    return Number(readFileSync(path, "utf8").trim()) || null;
  } catch {
    return null;
  }
}

/**
 * Takes the lock file at `path` (it holds the owner's pid) and returns a release function. While
 * a live process holds it, waits up to `waitMs`; a lock left by a dead process is taken over.
 */
export function acquireLock(path, opts = {}) {
  const {
    pid = process.pid,
    isAlive = processAlive,
    waitMs = 20 * 60_000,
    pollMs = 2_000,
    now = Date.now,
    sleep = sleepSync,
    onWait = () => {},
  } = opts;
  const deadline = now() + waitMs;
  let announced = false;
  for (;;) {
    try {
      const fd = openSync(path, "wx");
      writeSync(fd, String(pid));
      closeSync(fd);
      return () => {
        if (holder(path) === pid) unlinkSync(path);
      };
    } catch (e) {
      if (e.code !== "EEXIST") throw e;
    }
    const owner = holder(path);
    if (owner === null || !isAlive(owner)) {
      try {
        unlinkSync(path);
      } catch (e) {
        if (e.code !== "ENOENT") throw e;
      }
      continue;
    }
    if (now() >= deadline) {
      throw new Error(`lock ${path} held by process ${owner} for longer than ${Math.round(waitMs / 1000)} s`);
    }
    if (!announced) {
      onWait(owner);
      announced = true;
    }
    sleep(pollMs);
  }
}
