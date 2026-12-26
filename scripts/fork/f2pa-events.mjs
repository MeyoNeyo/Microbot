// Pure parts of the F2P Ascent test harness (scripts/fork/f2pascent-run.mjs): the run guard,
// parsing the plugin's "[F2PA] event=... key=value" log lines, deciding when a run must stop, and
// building summary.md. No I/O here, so f2pa-events.test.mjs covers it with `node --test`.

export const MARKER = "MICROBOT_USER_ASKED";
const PREFIX = "[F2PA] ";
const CONTEXT_LINES = 6;

/** Why the harness must not start, or null when the user asked for this run. */
export function refusal(env) {
  if (env[MARKER] === "1") return null;
  return [
    `Refusing to start the client: ${MARKER}=1 is not set.`,
    "The client logs in by itself (F2P Ascent turns on AutoLogin) and F2P Ascent acts in game,",
    "so a real run happens only when the user asks for one. Then run:",
    `  ${MARKER}=1 node scripts/fork/f2pascent-run.mjs [--minutes N]`,
  ].join("\n");
}

/** --minutes N (default 5); throws on anything else so a typo never runs the client for long. */
export function parseArgs(argv) {
  let minutes = 5;
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === "--minutes" && /^\d+(\.\d+)?$/.test(argv[i + 1] ?? "") && Number(argv[i + 1]) > 0) {
      minutes = Number(argv[++i]);
    } else {
      throw new Error(`unknown argument: ${argv[i]} (usage: [--minutes N])`);
    }
  }
  return { minutes };
}

/** Folder name for one run, sortable and valid on Windows: 2026-12-15T10-04-59. */
export const runDirName = (date) => date.toISOString().slice(0, 19).replace(/:/g, "-");

/** Parses one log line; null unless it carries an [F2PA] event. */
export function parseEvent(line) {
  const at = line.indexOf(PREFIX);
  if (at < 0) return null;
  const fields = {};
  for (const m of line.slice(at + PREFIX.length).matchAll(/(\w+)=("(?:[^"\\]|\\.)*"|\S*)/g)) {
    fields[m[1]] = m[2].startsWith('"') ? m[2].slice(1, -1).replace(/\\(.)/g, "$1") : m[2];
  }
  if (!fields.event) return null;
  const time = /^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})/.exec(line)?.[1] ?? null;
  return { time, event: fields.event, fields };
}

/** WARN/ERROR lines and exceptions go to events.log next to the [F2PA] lines. */
export const isProblemLine = (line) => /\] (WARN|ERROR) |Exception/.test(line);

/** A client that never came up or is out of memory: nothing in game can still be saved. */
function fatalReason(line) {
  if (/OutOfMemoryError|Exception in thread "main"/.test(line)) return `fatal: ${line.trim()}`;
  if (/Unable to start plugin (F2pAscentPlugin|AutoLoginPlugin)/.test(line)) return `plugin did not start: ${line.trim()}`;
  return null;
}

/** Why the run must stop at this line, or null to keep going. */
export function stopReason(line) {
  const e = parseEvent(line);
  if (e?.event === "runner" && e.fields.state === "FAILED") {
    return `runner FAILED at step ${e.fields.step}: ${e.fields.detail}`;
  }
  if (e?.event === "runner" && e.fields.state === "WAITING_FOR_EXECUTOR") {
    return `route reached ${e.fields.step}, which has no executor yet`;
  }
  if (e?.event === "runner" && e.fields.state === "IDLE" && e.fields.detail === "route complete") return "route complete";
  if (e?.event === "error") return `F2PA error in ${e.fields.where}: ${e.fields.reason}`;
  return fatalReason(line);
}

/** Name of the file in ~/.runelite that asks F2P Ascent to log out (SafeStop.java reads it). */
export const SAFE_STOP_FILE = "f2pascent-stop-request";
/** How long a stop waits for the logout: a fight to its end, and ten seconds after the last hit. */
export const LOGOUT_WAIT_MS = 3 * 60_000;

/** Whether F2P Ascent says that the player is out of the game, so the client may be killed. */
export function isLoggedOut(line) {
  const e = parseEvent(line);
  return e?.event === "safestop" && e.fields.result === "loggedout";
}

/** How long a stop waits for the grave: the walk back and three tries take less. */
export const GRAVE_WAIT_MS = 10 * 60_000;
const GRAVE_SETTLED = ["emptied", "left", "none"];

/**
 * Decides when the client may really be closed. After a death (event=death, or a grave found pending
 * after a restart) what was dropped is picked up first: a stop asked for meanwhile is held until
 * GraveCollector logs how the grave ended. Both functions return the reason to stop now, or null.
 */
export function createStopGate() {
  let gravePending = false;
  let held = null;
  const request = (reason) => {
    if (!gravePending) return reason;
    held ??= reason;
    return null;
  };
  return {
    request,
    onLine(line) {
      const e = parseEvent(line);
      if (e?.event === "death") gravePending = true;
      if (e?.event === "grave") {
        gravePending = !GRAVE_SETTLED.includes(e.fields.result);
        if (!gravePending && held) return `${held} (grave first: ${e.fields.result})`;
      }
      const fatal = fatalReason(line);
      if (fatal) return fatal;
      const reason = stopReason(line);
      return reason && request(reason);
    },
    /** The stop that waits for the grave, or null. */
    held: () => held,
  };
}

const cell = (v) => String(v ?? "-").replace(/\|/g, "\\|");
const table = (headers, rows) =>
  rows.length
    ? [`| ${headers.join(" | ")} |`, `|${headers.map(() => "---").join("|")}|`, ...rows.map((r) => `| ${r.map(cell).join(" | ")} |`)]
    : ["(none)"];

/**
 * summary.md for one run. `lines` is the whole client log; `startedAt`/`endedAt` are Dates;
 * `stoppedBecause` is the stop reason.
 */
export function buildSummary({ startedAt, endedAt, stoppedBecause, lines }) {
  const events = [];
  lines.forEach((line, index) => {
    const e = parseEvent(line);
    if (e) events.push({ ...e, index });
  });
  const of = (name) => events.filter((e) => e.event === name);
  const plans = of("plan");
  const last = plans.at(-1)?.fields;
  const doneSteps = of("done").at(-1)?.fields.steps;
  const failures = lines
    .map((line, index) => ({ index, reason: stopReason(line) }))
    .filter((f) => f.reason);
  const problems = lines.filter(isProblemLine).length;
  const seconds = Math.round((endedAt - startedAt) / 1000);

  return [
    "# F2P Ascent run",
    "",
    `- Started: ${startedAt.toISOString()}`,
    `- Ended: ${endedAt.toISOString()} (${seconds} s)`,
    `- Stopped because: ${stoppedBecause}`,
    `- Log lines: ${lines.length}, [F2PA] events: ${events.length}, WARN/ERROR/Exception lines: ${problems} (see events.log)`,
    "",
    "## Last plan",
    "",
    ...(last
      ? [`- Done: ${last.done}`, `- Prev: ${last.prev}`, `- Now: ${last.now}`, `- Next: ${last.next}`,
        ...(doneSteps ? [`- Done steps: ${doneSteps}`] : [])]
      : ["(no plan was logged: the account never got past login)"]),
    "",
    "## Step transitions",
    "",
    ...table(["time", "done", "prev", "now", "next"], plans.map((e) => [e.time, e.fields.done, e.fields.prev, e.fields.now, e.fields.next])),
    "",
    "## Runner states",
    "",
    ...table(["time", "state", "from", "step", "detail"], of("runner").map((e) => [e.time, e.fields.state, e.fields.from, e.fields.step, e.fields.detail])),
    "",
    "## Executor results",
    "",
    ...table(["time", "step", "result", "status"], of("executor").map((e) => [e.time, e.fields.step, e.fields.result, e.fields.status])),
    "",
    "## Deaths and graves",
    "",
    ...table(
      ["time", "event", "at", "result", "reason"],
      events
        .filter((e) => ["death", "grave"].includes(e.event))
        .map((e) => [e.time, e.event, e.fields.at, e.fields.result, e.fields.reason]),
    ),
    "",
    "## Start, login and AutoLogin",
    "",
    ...table(
      ["time", "event", "fields"],
      events
        .filter((e) => ["start", "stop", "config", "login", "autologin"].includes(e.event))
        .map((e) => [e.time, e.event, Object.entries(e.fields).filter(([k]) => k !== "event").map(([k, v]) => `${k}=${v}`).join(" ")]),
    ),
    "",
    "## Failures",
    "",
    ...(failures.length
      ? failures.flatMap((f) => [
          `### ${f.reason}`,
          "",
          `Log line ${f.index + 1}, with the lines around it:`,
          "",
          "```",
          ...lines.slice(Math.max(0, f.index - CONTEXT_LINES), f.index + CONTEXT_LINES + 1),
          "```",
          "",
        ])
      : ["(none)", ""]),
  ].join("\n");
}
