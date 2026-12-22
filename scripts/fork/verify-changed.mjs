#!/usr/bin/env node
// Change-scoped verification for this fork. The Stop hook runs it through .claude/verify-command.
// Checks only what the fork's own changes (everything differing from the merge-base with
// upstream) can break:
//   1. upstream drift: upstream-owned files the fork modified must be listed in
//      .claude/fork/upstream-patches.txt, so every upstream sync stays conflict-free
//   2. no compiled binaries committed under src/; the fork scripts' node tests when a script changed
//   3. compile main + test sources; changed files may not use APIs marked for removal
//   4. checkstyle (only when main Java changed)
//   5. unit tests related to the changed classes, plus the architecture guardrail tests
// The full suite runs after an upstream sync instead: node scripts/fork/verify-full.mjs
import { spawnSync } from "node:child_process";
import { existsSync, mkdirSync, readdirSync, readFileSync } from "node:fs";
import { basename, join } from "node:path";
import { fail, git, gradle as gradleAt, lines, repoRoot, testLine } from "./lib.mjs";
import { acquireLock } from "./lock.mjs";

const UPSTREAM_REF = process.env.UPSTREAM_REF ?? "upstream/development";
const ALLOWLIST = ".claude/fork/upstream-patches.txt";
const MAIN_SRC = "runelite-client/src/main/java/";
const TEST_SRC = "runelite-client/src/test/java/";
const GUARDRAILS = [
  "ClientThreadGuardrailTest",
  "QueryableTerminalGuardrailTest",
  "UnsafeUsageGuardTest",
  "WalkerArchitectureGuardTest",
];
const MAX_RELATED_TESTS = 60;

const root = repoRoot();
process.chdir(root);
// One Gradle test run per checkout at a time (see lock.mjs); a second run waits here.
mkdirSync(join(root, "build"), { recursive: true });
const releaseLock = acquireLock(join(root, "build", "gradle-tests.lock"), {
  onWait: (pid) => console.log(`waiting for the test run of process ${pid} to finish`),
});
process.on("exit", releaseLock);
const gradle = (tasks, extra = []) => gradleAt(root, [...tasks, ...extra]);

const mergeBase = git("merge-base", "HEAD", UPSTREAM_REF);
const changed = [
  ...new Set([...lines(git("diff", "--name-only", mergeBase)), ...lines(git("ls-files", "--others", "--exclude-standard"))]),
].sort();
const present = changed.filter((f) => existsSync(f));
console.log(`fork changes vs merge-base ${mergeBase.slice(0, 10)} (${UPSTREAM_REF}): ${changed.length} files`);

// 1. upstream drift
const allowed = new Set(
  existsSync(ALLOWLIST)
    ? lines(readFileSync(ALLOWLIST, "utf8")).map((l) => l.replace(/#.*/, "").trim()).filter(Boolean)
    : [],
);
const upstreamOwned = new Set(lines(git("ls-tree", "-r", "--name-only", mergeBase)));
const drift = changed.filter((f) => upstreamOwned.has(f) && !allowed.has(f));
if (drift.length) {
  fail("upstream drift: the fork modifies files owned by upstream", [
    ...drift,
    `Keep fork code in fork-owned files. If a patch to upstream is unavoidable, add the path to ${ALLOWLIST} with a reason.`,
  ]);
}
console.log("ok   upstream drift");

// 2. compiled binaries under src/
const binaries = lines(git("ls-files", "*/src/*.class", "*/src/*.jar"));
if (binaries.length) fail("compiled binaries are tracked under src/", [...binaries, "git rm --cached them; build output never belongs in git."]);
console.log("ok   no tracked binaries");

// 2b. the fork scripts' own node tests, when a fork script changed
if (changed.some((f) => f.startsWith("scripts/fork/") && f.endsWith(".mjs"))) {
  const nodeTests = readdirSync("scripts/fork").filter((f) => f.endsWith(".test.mjs")).map((f) => `scripts/fork/${f}`);
  if (nodeTests.length) {
    const env = { ...process.env };
    delete env.MICROBOT_USER_ASKED;
    const r = spawnSync(process.execPath, ["--test", ...nodeTests], { encoding: "utf8", env });
    if (r.status !== 0) fail("fork script tests (node --test)", [], `${r.stdout}${r.stderr}`);
    console.log(`ok   fork script tests: ${/ℹ pass (\d+)/.exec(r.stdout)?.[1] ?? "?"} passed`);
  }
}

// 3. compile
const javaChanged = present.filter((f) => f.startsWith("runelite-client/src/") && f.endsWith(".java"));
const buildChanged = changed.some((f) => /\.(kts|gradle)$|^gradle\//.test(f));
if (!javaChanged.length && !buildChanged) {
  console.log("skip compile, checkstyle and tests: no Java or build changes");
  process.exit(0);
}
const compile = gradle([":client:compileJava", ":client:compileTestJava"]);
if (!compile.ok) {
  fail("compile", lines(compile.out).filter((l) => /error:|What went wrong/.test(l)).slice(0, 40), compile.out);
}
console.log("ok   compile");

// 3b. APIs marked @Deprecated(forRemoval = true): upstream deletes them (as it did with
// Rs2GameObject), so fork code that uses them breaks on a later sync. Scanned from source, not
// from compiler warnings, because incremental compiles skip warnings for unchanged class files.
// A removal type is found by its simple name as a word (catches wildcard imports, same-package
// use, fully qualified use and Foo.class). When another, current type shares that simple name,
// only the fully qualified name counts, so the current type never triggers it. Removal methods
// are found as Owner.method( calls; instance calls and static imports of them are not caught.
function removalApis() {
  const types = new Map();
  const members = new Set();
  const typeNameCount = new Map();
  for (const f of walk(MAIN_SRC)) {
    const name = basename(f, ".java");
    typeNameCount.set(name, (typeNameCount.get(name) ?? 0) + 1);
    const src = readFileSync(f, "utf8");
    if (!src.includes("forRemoval")) continue;
    const pkg = /^package\s+([\w.]+);/m.exec(src)?.[1];
    for (const m of src.matchAll(/@Deprecated\s*\([^)]*forRemoval\s*=\s*true[^)]*\)/g)) {
      const decl = src.slice(m.index + m[0].length).split(/[{;=]/)[0];
      const type = /\b(class|interface|enum|record)\s+(\w+)/.exec(decl);
      if (type) types.set(type[2], `${pkg}.${type[2]}`);
      else {
        const method = /(\w+)\s*\($/.exec(decl.trimEnd()) ?? /(\w+)\s*\(/.exec(decl);
        if (method) members.add(`${name}.${method[1]}`);
      }
    }
  }
  return { types, members, ambiguous: (simple) => (typeNameCount.get(simple) ?? 0) > 1 };
}
const { types: removalTypes, members: removalMembers, ambiguous } = removalApis();
const esc = (s) => s.replace(/\./g, "\\.");
const removalUse = [];
for (const f of javaChanged.filter((f) => !f.startsWith(TEST_SRC))) {
  const src = readFileSync(f, "utf8").replace(/\/\*[\s\S]*?\*\/|\/\/.*$/gm, "");
  for (const [simple, fqn] of removalTypes) {
    if (basename(f, ".java") === simple) continue;
    const pattern = ambiguous(simple) ? `\\b${esc(fqn)}\\b` : `\\b${simple}\\b`;
    if (new RegExp(pattern).test(src)) removalUse.push(`${f}: uses ${fqn}`);
  }
  for (const member of removalMembers) {
    if (new RegExp(`\\b${esc(member)}\\s*\\(`).test(src)) removalUse.push(`${f}: calls ${member}()`);
  }
}
if (removalUse.length) {
  fail("changed files use APIs marked for removal (upstream deletes these; use the replacement named in the @deprecated javadoc)", removalUse);
}
console.log(`ok   no removal-API use (${removalTypes.size} types, ${removalMembers.size} methods marked forRemoval)`);

// 4. checkstyle
const mainChanged = javaChanged.filter((f) => f.includes("/src/main/"));
if (mainChanged.length) {
  const cs = gradle([":client:checkstyleMain"]);
  if (!cs.ok) fail("checkstyle", lines(cs.out).filter((l) => /\[(ERROR|WARN)\]|What went wrong/.test(l)).slice(0, 40), cs.out);
  console.log("ok   checkstyle");
}

// 5. related tests + guardrails
function walk(dir, out = []) {
  for (const e of readdirSync(dir, { withFileTypes: true })) {
    const p = join(dir, e.name);
    if (e.isDirectory()) walk(p, out);
    else if (e.name.endsWith(".java")) out.push(p.replace(/\\/g, "/"));
  }
  return out;
}
const testFiles = existsSync(TEST_SRC) ? walk(TEST_SRC) : [];
const testName = (f) => basename(f, ".java");
// Tests changed here or named after a changed class come first, so the cap never drops those.
const direct = new Set(javaChanged.filter((f) => f.startsWith(TEST_SRC) && /Tests?$/.test(testName(f))).map(testName));
const related = new Set();
for (const f of mainChanged.filter((f) => f.startsWith(MAIN_SRC))) {
  const cls = testName(f);
  const word = new RegExp(`\\b${cls}\\b`);
  for (const t of testFiles) {
    const name = testName(t);
    if (!/Tests?$/.test(name)) continue;
    if (name.startsWith(cls)) direct.add(name);
    else if (word.test(readFileSync(t, "utf8"))) related.add(name);
  }
}
const relatedList = [...new Set([...[...direct].sort(), ...[...related].sort()])];
if (relatedList.length > MAX_RELATED_TESTS) {
  console.log(`note related tests capped at ${MAX_RELATED_TESTS} of ${relatedList.length}; run verify-full.mjs for all`);
}
const selected = [...new Set([...relatedList.slice(0, MAX_RELATED_TESTS), ...GUARDRAILS])];
console.log(`tests: ${selected.length} classes (${Math.min(relatedList.length, MAX_RELATED_TESTS)} related + guardrails)`);
// --rerun: an up-to-date task runs no tests and would report "0 passed" as green.
const tests = gradle([":client:runUnitTests", "--rerun"], selected.flatMap((n) => ["--tests", `*.${n}`]));
const passed = lines(tests.out).filter(testLine("PASSED")).length;
const failed = lines(tests.out).filter(testLine("FAILED"));
if (!tests.ok) fail(`unit tests (${passed} passed, ${failed.length} failed)`, failed.length ? failed : lines(tests.out).slice(-25));
if (passed === 0) fail("unit tests: none ran, so nothing was proven", lines(tests.out).slice(-25));
console.log(`ok   unit tests: ${passed} passed`);
console.log("\nverify-changed: GREEN");
