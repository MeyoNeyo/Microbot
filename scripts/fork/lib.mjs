// Shared helpers for the fork's own scripts (scripts/fork/*.mjs).
import { spawnSync } from "node:child_process";
import { join } from "node:path";

export const lines = (s) => s.split(/\r?\n/).filter(Boolean);

export function git(...args) {
  const r = spawnSync("git", args, { encoding: "utf8", maxBuffer: 256 * 1024 * 1024 });
  if (r.status !== 0) throw new Error(`git ${args.join(" ")} failed: ${r.stderr.trim()}`);
  return r.stdout.trim();
}

export const repoRoot = () => git("rev-parse", "--show-toplevel");

// Windows runs .bat files only through cmd.exe, and cmd.exe here does not search the current
// directory, so the wrapper is always called by absolute path. Arguments never contain spaces.
export function gradleCommand(root, args) {
  return process.platform === "win32"
    ? { cmd: `"${join(root, "gradlew.bat")}" ${args.join(" ")}`, argv: [], shell: true }
    : { cmd: join(root, "gradlew"), argv: args, shell: false };
}

export function gradle(root, args) {
  const all = [...args, "--console=plain"];
  console.log(`$ gradlew ${all.join(" ")}`);
  const { cmd, argv, shell } = gradleCommand(root, all);
  const r = spawnSync(cmd, argv, { cwd: root, shell, encoding: "utf8", maxBuffer: 256 * 1024 * 1024 });
  return { ok: r.status === 0, out: `${r.stdout ?? ""}${r.stderr ?? ""}` };
}

export const testLine = (status) => (l) => !l.startsWith(">") && l.includes(" > ") && l.endsWith(` ${status}`);

export function fail(title, details, out = "") {
  console.error(`\nFAIL ${title}`);
  for (const d of details.length ? details : lines(out).slice(-25)) console.error(`  ${d}`);
  process.exit(1);
}
