# Human inbox

Things only the user can do. Each item: what, why, exact steps.

## Open

- 2026-12-15: **Give the active Microbot profile the F2P account's login.** F2P Ascent now turns
  on AutoLogin at client start, and AutoLogin logs in with the active profile's account. Claude
  never reads or writes credentials.
  Steps: in the client, open the Microbot side panel > Profile Manager, select (or create) the
  profile for the F2P account, fill in the login and password (or import the Jagex account), and
  load it so it shows ACTIVE. Use a free account: the profile's membership is read from the game,
  and a profile recorded as member may be sent to a members world. Check: the next client start logs no
  `[F2PA] event=autologin problem=...` line (`no-credentials`, `no-profile` or
  `profile-marked-member`). To keep the client from logging in, untick F2P Ascent's
  "Log in automatically on an F2P world" and turn AutoLogin off.

## Done

- 2026-12-14: fork `main` pointed at upstream `main` (force-with-lease, approved by the user).
  Old state kept locally as `backup/origin-main-pre-sync-2026-12-14`.
