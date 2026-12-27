# Community review — flagged tier (maintainer, 2026-12-20)

Three tiers for community flows. Personal flows are unrestricted.

1. **Blocked** — never shareable/importable: shell, Termux, HTTP, run-flow,
   tap/type/read-screen, settings, SMS/call, location, files, custom intent,
   lock, screenshot, etc. Enforced by `Community.unsafeReason()`.
2. **Flagged** — sensitive-but-allowed: clipboard overwrite, open-app, DND,
   volume, TTS, maps, alarm/timer, ringer, media. Rationale: clipboard +
   open-app can chain into Termux (write a command, open Termux, paste), and
   the rest change device state or announce on someone else's phone.
   Enforced by `Community.flaggedReason()`.
3. **Safe** — everything else allowed (notification, toast, vibrate, …).

## How a flagged flow is paused

- In-app submission shows **⚠ FLAGGED - PENDING REVIEW** with the reason.
- The submitted JSON carries `"flagged": true, "reviewed": false,
  "flagReason": "…"`.
- GitHub submissions for flagged flows target **`flows-pending/`** in
  `OniRyuk/oni-automate-community`, never `flows/`. The app only fetches
  `flows/`, so a flagged flow cannot appear in Community even if merged
  as-is. Share-JSON submissions use subject
  `FLAGGED - PENDING REVIEW: Karakuri community submission: <name>`.
- In the app list, any flow whose JSON says `flagged && !reviewed` is hidden
  (all categories + search). Legacy flows merged before this tier have
  neither field — they were already reviewed to get merged, so they stay
  visible with a ⚠ badge and a preview warning instead of vanishing.
- No paywall: F-Droid-compatible, CashApp tips model unchanged.

## maintainer approval step (GitHub side, his go required)

Nothing here is pushed automatically. To approve a flagged flow, maintainer:
1. Reviews the PR/file in `flows-pending/` — does it do only what it claims?
2. Moves the file to `flows/` and sets `"reviewed": true` in its JSON.
3. Merges. It then appears in Community (still badged ⚠, imports start OFF).

Optional repo-side extras maintainer may add later (not done): a `flagged` /
`pending-review` label, a PR template asking submitters to explain sensitive
actions, and branch protection requiring his review on `flows/**`.
