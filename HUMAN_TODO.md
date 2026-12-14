# Human inbox

Things only the user can do. Each item: what, why, exact steps.

## Open

- **Point GitHub `main` of the fork at upstream `main`.** The fork's `main` is 4699 commits
  behind chsami `main`; `development` is already in sync. The old state is kept locally as
  `backup/origin-main-pre-sync-2026-12-14`. Claude may push to `main` now, but this one
  overwrites history (force-with-lease), so it waits for an explicit go:
  `git branch -f main upstream/main && git push --force-with-lease origin main`

## Done
