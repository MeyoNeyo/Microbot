@../../AGENTS.md

# MicrobotFork (MeyoNeyo/Microbot)

Private fork of [chsami/Microbot](https://github.com/chsami/Microbot) for one user. `AGENTS.md` (imported above)
is upstream's and applies in full. This file adds the fork's own rules. Upstream owns everything
it tracks, including `CLAUDE.MD`. The fork owns `.claude/rules/fork.md` (this file), `HUMAN_TODO.md`, `scripts/fork/`, `docs/fork/`,
`.claude/fork/`, `.claude/verify-command`, `parked-plugins/` and its own plugin packages. Own plugins carry the mark `AuthorMark.KHALDOYO` (a blue K) in their name.

## Goal of the fork

Stay one command away from upstream, and carry a small set of own plugins on top
(currently parked: `wildyrunite`, `wineofzamorak`, see `parked-plugins/README.md`).

## Commands

| What | Command | When |
|---|---|---|
| Verify my change | `node scripts/fork/verify-changed.mjs` | runs itself on every Stop (via `.claude/verify-command`) |
| Full suite (~5000 tests, ~12 min) | `node scripts/fork/verify-full.mjs` | once after an upstream sync; run in the background |
| Sync with upstream | `node scripts/fork/sync-upstream.mjs` | when the fork is behind; then verify-full |
| Stop a running client | `node scripts/fork/f2pa-stop.mjs` | always; never kill the run: it leaves the player in the game |
| Compile only | `./gradlew :client:compileJava` | quick inner loop |
| Real-client test of F2P Ascent | `MICROBOT_USER_ASKED=1 node scripts/fork/f2pascent-run.mjs [--minutes N]` | only when the user asks for a real test; read `build/f2pascent-runs/<time>/summary.md`, then `events.log` |

`verify-changed` checks only what the fork's own changes can break: upstream drift, tracked
binaries, the fork scripts' `node --test` files, compile, use of APIs marked `forRemoval`,
checkstyle, and the unit tests related to the changed classes plus the four architecture
guardrail tests. Never run the full suite per change.

## How to work

- Non-trivial work (bug, feature, refactor, perf, investigation): follow the pstack playbooks.
  Read `~/.claude/plugins/cache/cursor-plugins/pstack/<version>/skills/poteto-mode/SKILL.md`
  and the matching `playbooks/<name>.md`, and name the principles you applied. Small, clear
  edits: just do them.
- One branch per task: `claude/<topic>`, from `development`. Small commits, English messages.
- Bug: reproduce first (failing test, log or CLI output), then fix. The test fails without the fix.
- Done means `verify-changed` is green **and** the behavior was observed on the real client when
  it touches game behavior. Say "not verified" when it was not, and why.
- Keep fork code in fork-owned files so syncs stay conflict-free. Patching an upstream file is
  the last resort: list it in `.claude/fork/upstream-patches.txt` with the reason.
- New code uses the current APIs (`Microbot.getRs2TileObjectCache().query()` and friends), never
  types or methods marked `@Deprecated(forRemoval = true)`.
- Record reversible decisions you made on your own in `docs/fork/DECISIONS.md` (date, choice, why).

## Autonomy (granted by the user, 2026-12-14)

Allowed without asking: commit, push to `origin` (the fork, `main` included), open and merge PRs
on `MeyoNeyo/Microbot`, merge a green `claude/*` branch into `development`.
The user is the sole author: no Co-Authored-By, "Generated with" or session lines.

Ask first, or put it in `HUMAN_TODO.md`:
- anything that reaches chsami/upstream or other people (push, PR, issue, comment);
- starting the client: only when the user asks for a real test, and only through
  `f2pascent-run.mjs`, which refuses without `MICROBOT_USER_ASKED=1`. The user decided on
  2026-12-15 that a started client may log in by itself (F2P Ascent turns on AutoLogin for an
  F2P world) and that F2P Ascent may act as soon as the player is in the world;
- deleting data, branches `main`/`development`/`backup/*`, or rewriting pushed history.

## Rule → enforced by

| Rule | Enforced by |
|---|---|
| Never push, PR, comment or call the API towards chsami/upstream | guard profile `~/.claude/hooks/serti/profiles/microbotfork.mjs` |
| Never change where git fetches or pushes (remotes, `remote.*.url`, `insteadOf`) | guard profile |
| Force-push only to an explicitly named `claude/*` branch; never delete `main`, `development` or `backup/*` | guard profile |
| Never discard uncommitted work (`reset --hard`, `checkout -- .`, `checkout -f`, `switch --discard-changes`, `stash drop`) | guard profile |
| No secrets or account files staged | guard profile |
| Claude starts the client (which then logs in and lets F2P Ascent act) only when the user asks for a real test | guard profile blocks `f2pascent-run` without the `MICROBOT_USER_ASKED=1` prefix; the harness refuses without it too (`scripts/fork/f2pa-events.test.mjs`) |
| The player is logged out, out of combat, before the client closes | `SafeStop` + the harness, on every stop; `SafeStopTest`, `f2pa-events.test.mjs`. Killing the task from outside bypasses it: use `f2pa-stop.mjs` |
| User is the sole author | `attribution` in `~/.claude/settings.json` + guard rule `claude-attribution` + `.git/hooks/commit-msg` (local, not versioned) |
| Pushes default to the fork | `git config remote.pushDefault origin` |
| Fork code stays out of upstream files | `verify-changed` (upstream drift) |
| No build output in git | `verify-changed` (tracked binaries) |
| No `forRemoval` APIs in fork code | `verify-changed` (source scan) |
| Code compiles, checkstyle passes, related tests pass | `verify-changed`, run by the Stop hook |
| Architecture rules (client thread, queryables, walker) | upstream guardrail tests, always run by `verify-changed` |
| One Gradle test run per checkout at a time (parallel runs report 0 tests on Windows) | `scripts/fork/lock.mjs`, taken by `verify-changed` and `verify-full`; `lock.test.mjs` |
| Harness parsing, stop rules and refusal behave | `node --test` on `scripts/fork/*.test.mjs`, run by `verify-changed` |
| Guard profile behaves as intended | `node ~/.claude/hooks/serti/profiles/microbotfork.test.mjs` |

A correction that happens twice becomes a row here, enforced as high as it goes: structure,
then a check or test, and only then a sentence in this file.
