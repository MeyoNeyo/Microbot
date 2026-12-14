# Fork decision log

Reversible decisions made without asking, newest first. Date, choice, why.

## 2026-12-14

- **Synced with upstream; kept only `wildyrunite` and `wineofzamorak`.** The user judged the other
  own plugins not worth porting. Both kept plugins use the removed `Rs2GameObject` API, so they
  live in `parked-plugins/` (outside the build) until ported.
- **Reverted the three small edits to upstream files** (`Microbot`, `ShortestPathPlugin`,
  `BankLocation`). Nothing kept used them, and every upstream edit is a future merge conflict.
- **Verification is change-scoped.** The full suite (~5000 tests, ~12 min, nearly all upstream
  code) runs once per upstream sync; each change runs only related tests plus the guardrails.
  Measured: incremental compile 1 s, guardrail tests 22 s, checkstyle 15 s.
- **Removal-API check scans source, not compiler warnings.** Incremental compiles do not repeat
  `[removal]` warnings for unchanged class files, so a warning-based check passed a file that
  imported `Rs2Npc`. The source scan caught it.
- **PMD is not part of verification.** `runelite-client/pmd-ruleset.xml` contains no rules.
- **Fork scripts are Node, not bash.** The Stop hook runs the verify command through `cmd.exe`,
  where `bash` may resolve to WSL instead of Git Bash.
- **Fork rules live in `.claude/rules/fork.md`, not `CLAUDE.md`.** Upstream tracks `CLAUDE.MD`
  (upper case; Windows hid the clash), so editing it would conflict on every sync. The drift
  check caught this on its first real run.
- **Guard profile for this repo** lives in `~/.claude/hooks/serti/profiles/`, outside the repo,
  so repository content cannot loosen its own guardrails.
