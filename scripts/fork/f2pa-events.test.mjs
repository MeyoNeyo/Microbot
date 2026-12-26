// node --test scripts/fork/f2pa-events.test.mjs
import assert from "node:assert/strict";
import { test } from "node:test";
import { buildSummary, createStopGate, isLoggedOut, isProblemLine, parseArgs, parseEvent, refusal, runDirName, stopReason } from "./f2pa-events.mjs";

const at = (time, rest) => `2026-12-15 ${time} CET [f2p-ascent-reader] INFO  n.r.c.p.m.f.F2pAscentScript - ${rest}`;

test("refuses without the user's marker and says why and how", () => {
  for (const env of [{}, { MICROBOT_USER_ASKED: "0" }, { MICROBOT_USER_ASKED: "yes" }]) {
    const why = refusal(env);
    assert.match(why, /MICROBOT_USER_ASKED=1 is not set/);
    assert.match(why, /logs in by itself/);
  }
  assert.equal(refusal({ MICROBOT_USER_ASKED: "1" }), null);
});

test("importing the harness starts nothing", async () => {
  delete process.env.MICROBOT_USER_ASKED;
  const harness = await import("./f2pascent-run.mjs");
  assert.deepEqual(Object.keys(harness), []);
});

test("minutes default to 5 and anything unknown is rejected", () => {
  assert.deepEqual(parseArgs([]), { minutes: 5 });
  assert.deepEqual(parseArgs(["--minutes", "2"]), { minutes: 2 });
  assert.throws(() => parseArgs(["--minutes", "0"]), /unknown argument/);
  assert.throws(() => parseArgs(["--minuts", "2"]), /unknown argument/);
});

test("the client may be killed only once F2P Ascent says the player is out of the game", () => {
  assert.equal(isLoggedOut(at("19:10:00", "[F2PA] event=safestop result=loggedout")), true);
  assert.equal(isLoggedOut(at("19:10:00", "[F2PA] event=login loggedIn=false")), false);
  assert.equal(isLoggedOut(at("19:10:00", "[F2PA] event=eat item=379")), false);
});

test("run folders sort by time and are valid Windows names", () => {
  assert.equal(runDirName(new Date("2026-12-15T10:04:59.123Z")), "2026-12-15T10-04-59");
});

test("parses an [F2PA] line with bare, quoted and escaped values", () => {
  const e = parseEvent(at("10:00:01", '[F2PA] event=executor step=bank-snapshot result=FAILED status="Bank \\"A\\" (3/3)" note=""'));
  assert.deepEqual(e, {
    time: "2026-12-15 10:00:01",
    event: "executor",
    fields: { event: "executor", step: "bank-snapshot", result: "FAILED", status: 'Bank "A" (3/3)', note: "" },
  });
  assert.equal(parseEvent(at("10:00:01", "F2P Ascent: something else")), null);
});

test("problem lines are WARN, ERROR and exceptions", () => {
  assert.ok(isProblemLine("2026-12-15 10:00:00 CET [main] WARN  x.Y - slow"));
  assert.ok(isProblemLine("2026-12-15 10:00:00 CET [main] ERROR x.Y - broke"));
  assert.ok(isProblemLine("java.lang.IllegalStateException: boom"));
  assert.ok(!isProblemLine(at("10:00:00", "[F2PA] event=start dryRun=false")));
});

test("stops on a failed runner, an F2PA error and fatal lines, not on other events", () => {
  assert.equal(
    stopReason(at("10:00:02", '[F2PA] event=runner state=FAILED from=WORKING step=bank-snapshot detail="No bank (3/3)"')),
    "runner FAILED at step bank-snapshot: No bank (3/3)",
  );
  assert.equal(
    stopReason(at("10:00:02", '[F2PA] event=error where=reader reason="java.lang.NullPointerException: x"')),
    "F2PA error in reader: java.lang.NullPointerException: x",
  );
  assert.match(stopReason('Exception in thread "main" java.lang.RuntimeException'), /^fatal: /);
  assert.match(stopReason("ERROR n.r.c.p.PluginManager - Unable to start plugin F2pAscentPlugin"), /^plugin did not start/);
  assert.equal(stopReason(at("10:00:02", "[F2PA] event=runner state=WORKING from=IDLE step=bank-snapshot detail=x")), null);
  assert.equal(stopReason("2026-12-15 10:00:00 CET [main] ERROR x.Y - some other plugin failed"), null);
});

test("stops where the coded route ends: the first step without an executor", () => {
  assert.equal(
    stopReason(at("10:00:02", '[F2PA] event=runner state=WAITING_FOR_EXECUTOR from=WORKING step=melee-20 detail=""')),
    "route reached melee-20, which has no executor yet",
  );
});

test("stops when the whole route is done, and not when the runner is idle for another reason", () => {
  assert.equal(
    stopReason(at("10:00:02", '[F2PA] event=runner state=IDLE from=WORKING step=- detail="route complete"')),
    "route complete",
  );
  assert.equal(stopReason(at("10:00:02", '[F2PA] event=runner state=IDLE from=WORKING step=- detail=""')), null);
});

const death = at("10:00:01", '[F2PA] event=death at="WorldPoint(x=1, y=2, plane=0)"');
const grave = (result) => at("10:01:00", `[F2PA] event=grave result=${result} step=melee-20`);
const failed = at("10:00:02", "[F2PA] event=runner state=FAILED from=WORKING step=melee-20 detail=Stuck");

test("without a death a stop is not held", () => {
  const gate = createStopGate();
  assert.equal(gate.request("time limit"), "time limit");
  assert.equal(gate.onLine(failed), "runner FAILED at step melee-20: Stuck");
  assert.equal(gate.held(), null);
});

test("after a death the client stays until the grave is dealt with", () => {
  for (const result of ["emptied", "left", "none"]) {
    const gate = createStopGate();
    assert.equal(gate.onLine(death), null);
    assert.equal(gate.held(), null);
    assert.equal(gate.onLine(failed), null);
    assert.equal(gate.request("time limit"), null);
    assert.equal(gate.held(), "runner FAILED at step melee-20: Stuck");
    assert.equal(gate.onLine(grave("pending")), null);
    assert.equal(gate.onLine(grave(result)), `runner FAILED at step melee-20: Stuck (grave first: ${result})`);
  }
});

test("a grave from before a restart holds the stop too, and a settled one no longer does", () => {
  const gate = createStopGate();
  gate.onLine(grave("pending"));
  assert.equal(gate.request("time limit"), null);

  const settled = createStopGate();
  settled.onLine(death);
  assert.equal(settled.onLine(grave("emptied")), null);
  assert.equal(settled.request("time limit"), "time limit");
});

test("a fatal line does not wait for a grave", () => {
  const gate = createStopGate();
  gate.onLine(death);
  assert.match(gate.onLine('Exception in thread "main" java.lang.RuntimeException'), /^fatal: /);
});

test("summary has the last plan, every transition and result, and failures with context", () => {
  const lines = [
    at("10:00:00", "[F2PA] event=start dryRun=false showOverlay=true tradeTick=false autoLogin=true"),
    at("10:00:00", '[F2PA] event=autologin changed="Members Only:false,usePreferredWorld:false"'),
    at("10:00:20", "[F2PA] event=login loggedIn=true"),
    at("10:00:21", "[F2PA] event=plan done=0/27 prev=- now=bank-snapshot next=quest-cooks-assistant,quest-sheep-shearer"),
    at("10:00:22", '[F2PA] event=executor step=bank-snapshot result=WORKING status="Bank opened"'),
    at("10:00:22", '[F2PA] event=runner state=WORKING from=WAITING step=bank-snapshot detail="Bank opened"'),
    at("10:00:30", "[F2PA] event=plan done=1/27 prev=bank-snapshot now=quest-cooks-assistant next=quest-sheep-shearer"),
    at("10:00:30", "[F2PA] event=done steps=bank-snapshot"),
    "filler 1",
    at("10:00:40", '[F2PA] event=runner state=FAILED from=WORKING step=quest-cooks-assistant detail="Stuck (3/3)"'),
    "filler 2",
  ];

  const md = buildSummary({
    startedAt: new Date("2026-12-15T09:00:00Z"),
    endedAt: new Date("2026-12-15T09:01:00Z"),
    stoppedBecause: "runner FAILED at step quest-cooks-assistant: Stuck (3/3)",
    lines,
  });

  assert.match(md, /- Stopped because: runner FAILED at step quest-cooks-assistant: Stuck \(3\/3\)/);
  assert.match(md, /\(60 s\)/);
  assert.match(md, /- Done: 1\/27\n- Prev: bank-snapshot\n- Now: quest-cooks-assistant\n- Next: quest-sheep-shearer\n- Done steps: bank-snapshot/);
  assert.match(md, /\| 2026-12-15 10:00:21 \| 0\/27 \| - \| bank-snapshot \| quest-cooks-assistant,quest-sheep-shearer \|/);
  assert.match(md, /\| 2026-12-15 10:00:22 \| bank-snapshot \| WORKING \| Bank opened \|/);
  assert.match(md, /\| 2026-12-15 10:00:40 \| FAILED \| WORKING \| quest-cooks-assistant \| Stuck \(3\/3\) \|/);
  assert.match(md, /\| 2026-12-15 10:00:20 \| login \| loggedIn=true \|/);
  assert.match(md, /### runner FAILED at step quest-cooks-assistant: Stuck \(3\/3\)\n\nLog line 10, with the lines around it:\n\n```\n[^`]*filler 1\n[^`]*filler 2\n```/);
});

test("a run that never logged in says so", () => {
  const md = buildSummary({ startedAt: new Date(0), endedAt: new Date(5000), stoppedBecause: "time limit", lines: ["boot"] });
  assert.match(md, /no plan was logged/);
  assert.match(md, /## Failures\n\n\(none\)/);
});
