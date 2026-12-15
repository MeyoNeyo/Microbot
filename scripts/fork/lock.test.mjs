import assert from "node:assert/strict";
import { existsSync, mkdtempSync, readFileSync, unlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { acquireLock } from "./lock.mjs";

const lockPath = () => join(mkdtempSync(join(tmpdir(), "fork-lock-")), "gradle-tests.lock");

test("takes a free lock, writes its pid, and frees it on release", () => {
  const path = lockPath();
  const release = acquireLock(path, { pid: 111, isAlive: () => true });
  assert.equal(readFileSync(path, "utf8"), "111");
  release();
  assert.equal(existsSync(path), false);
});

test("waits while a live process holds the lock, then takes it once it is freed", () => {
  const path = lockPath();
  writeFileSync(path, "222");
  let waits = 0;
  const release = acquireLock(path, {
    pid: 111,
    isAlive: () => true,
    sleep: () => {
      waits++;
      if (waits === 3) unlinkSync(path);
    },
  });
  assert.equal(waits, 3);
  assert.equal(readFileSync(path, "utf8"), "111");
  release();
});

test("takes over a lock whose holder is dead", () => {
  const path = lockPath();
  writeFileSync(path, "333");
  const release = acquireLock(path, { pid: 111, isAlive: (pid) => pid !== 333, sleep: () => assert.fail("no wait") });
  assert.equal(readFileSync(path, "utf8"), "111");
  release();
});

test("gives up with the holder's pid after the wait limit", () => {
  const path = lockPath();
  writeFileSync(path, "444");
  let now = 0;
  assert.throws(
    () => acquireLock(path, { pid: 111, isAlive: () => true, waitMs: 1000, pollMs: 400, now: () => now, sleep: (ms) => (now += ms) }),
    /held by process 444/,
  );
});

test("release leaves a lock that another process took over alone", () => {
  const path = lockPath();
  const release = acquireLock(path, { pid: 111, isAlive: () => true });
  writeFileSync(path, "555");
  release();
  assert.equal(readFileSync(path, "utf8"), "555");
});
