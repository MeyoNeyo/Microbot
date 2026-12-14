#!/usr/bin/env node
// Brings the fork up to date with chsami/Microbot in one repeatable step:
//   1. fetch upstream and origin, refuse a dirty tree
//   2. branch claude/upstream-sync-<date> from development
//   3. merge upstream/development (stops and lists files on conflicts)
//   4. compile, listing the fork files that broke against the new upstream API
// Then run the full suite (verify-full.mjs) and, when green, fast-forward development and push.
// Never pushes to the upstream remote.
import { spawnSync } from "node:child_process";
import { fail, git, gradle, lines, repoRoot } from "./lib.mjs";

const root = repoRoot();
process.chdir(root);
const UPSTREAM = "upstream/development";

if (lines(git("status", "--porcelain")).length) fail("working tree is not clean", ["commit or stash first"]);
console.log("$ git fetch upstream && git fetch origin");
git("fetch", "--quiet", "upstream");
git("fetch", "--quiet", "origin");

const behind = Number(git("rev-list", "--count", `development..${UPSTREAM}`));
if (behind === 0) {
  console.log("development already contains upstream/development; nothing to sync");
  process.exit(0);
}
const branch = `claude/upstream-sync-${new Date().toISOString().slice(0, 10)}`;
console.log(`development is ${behind} commits behind ${UPSTREAM}; merging on ${branch}`);
git("switch", "-c", branch, "development");

const merge = spawnSync("git", ["merge", "--no-ff", "--no-edit", "-m", "Merge upstream/development (chsami/Microbot) into development", UPSTREAM], {
  encoding: "utf8",
});
if (merge.status !== 0) {
  fail("merge conflicts; resolve them, commit, then rerun the compile step", lines(git("diff", "--name-only", "--diff-filter=U")));
}
console.log("ok   merged without conflicts");

const compile = gradle(root, [":client:compileJava", ":client:compileTestJava"]);
if (!compile.ok) {
  const broken = [...new Set(lines(compile.out).filter((l) => l.includes("error:")).map((l) => l.split(/\.java:\d+:/)[0].replace(/^.*?(runelite-client)/i, "$1") + ".java"))];
  fail("compile against the new upstream failed; port these files (often an upstream API removal)", broken, compile.out);
}
console.log("ok   compiles against new upstream");
console.log(`\nNext: node scripts/fork/verify-full.mjs, then on green:\n  git switch development && git merge --ff-only ${branch} && git push origin development`);
