# Karakuri

An Android automation app — a user-friendly Automate alternative,
with dev-level power under the hood.
Your phone, on strings. (Renamed from "Oni Automate" 2026-12-17; package
`com.oniryuk.automate` and the GitHub repo names stay the same so updates
and community links keep working.)
Package `com.oniryuk.automate`, pure Java, no dependencies, black/crimson/gold.

## Build
`./build.sh` — needs JDK 17 + Android build-tools 34 + platform 34
(defaults to `~/workspace/tools/`; override `JAVA_HOME` / `ANDROID_HOME`).
Produces signed `Karakuri.apk` (debug keystore generated on first build —
keep `debug.keystore`, updates must be signed with the same key).

## Install
Copy APK to phone, then via Shizuku shell:
`cp /sdcard/Download/Karakuri.apk /data/local/tmp/ && pm install -r /data/local/tmp/Karakuri.apk`

## Architecture
- `MainActivity` — all UI (programmatic views): home, multi-step editor,
  community browse/preview/share, activity log, Advanced/Dev tools.
- `EngineService` — foreground service (specialUse). Polls time / battery /
  interval / app-open every 30s; charger, screen on/off via receivers;
  Wi-Fi connect/disconnect via `ConnectivityManager.NetworkCallback`.
- `Actions` — sequential step runner on a background thread. Delay, shell
  and HTTP block that thread, never the UI. Every step is condition-gated,
  timed, and logged with variable values.
- `Vars` — `%VAR` expansion. Built-ins: `%BATT %TIME %DATE %CHARGING %FLOW`.
  Per-run variables from Set-variable steps and shell/HTTP "save to variable".
- `Flow` — model + JSON. `Store` — SharedPreferences persistence + log.
- `Community` — GitHub-backed shared flows + safety gate.
- `KarakuriAccessibilityService` + `Ui` — 3.0 UI automation: find/tap/type/
  scroll inside other apps (AutoInput class), foreground-app detection,
  Screen inspector dump. the user enables it in Settings > Accessibility.
- `KarakuriNotificationListener` + `NotifStore` — wait-for-reply steps and
  notification triggers. the user grants Notification access in Settings.
- `Match` — pure text/filter matching (JVM-testable, no Android deps).

## Flows
Triggers: time of day (TimePicker or typed HH:MM), battery below/above %,
charger plugged/unplugged, every N minutes, Wi-Fi connected (optional SSID
filter, best-effort) / disconnected, screen on/off, app opened (needs
Usage access grant; degrades gracefully without it).
Actions (multi-step, ordered, reorderable): notification, toast, open app,
open website, vibrate, flashlight, shell command (app sandbox, optional
output→variable), Termux command (`-c …` runs as one shell command; needs
`allow-external-apps=true` in `~/.termux/termux.properties`), wait/delay,
set variable, HTTP GET/POST (10s timeout, response→variable, failures save
as `ERROR …`), copy to clipboard, set volume, speak text (TTS), run another
flow (nesting capped), Do Not Disturb (needs policy access).
Per-step IF conditions: battery above/below, charging/not, time window
HH:MM-HH:MM, variable equals/contains (`NAME=value`).

3.0 triggers: Bluetooth on/off, airplane on/off, DND on/off, headphones
plugged in, phone unlocked, notification arrives (`package|words` filter;
reply in `%NOTIF_APP/%NOTIF_TITLE/%NOTIF_TEXT` — the "when responded to,
do this" trigger). App-open prefers Accessibility, UsageStats fallback.
3.0 steps (grouped picker: Basic / Apps & UI / Messages & Notifications /
Settings / Dev): wait for app, wait for text (`%FOUND/%FOUND_TEXT`),
tap text/description/view-ID/position-%, long-press, type text (focused or
targeted `desc:`/`id:`/`text:`), clear field, scroll, swipe, Back/Home/
Recents/Notifications, read text from screen → variable, wait for
notification (reply), jump-to-step (condition-gated = if/else, 50-jump loop
cap), settings toggle (Wi-Fi panel / Bluetooth direct / airplane page /
rotation), brightness, screen timeout, open Settings page. Android limits
are stated in-step, never faked. Screen inspector (Dev tools) dumps the
current app's labels/descriptions/IDs so exact tap targets can be found.
Login safety: never hardcode passwords in flows, never share such flows;
use `%PASSWORD` set by the user, personal flows only, nothing stored new.

Templates: 22 starters (battery, charging, reminders, hydration, stretch,
storage check, DEV: HTTP health check, Termux battery log, morning
`oni` report, clipboard timestamp, plus 3.0: Message someone + wait for
reply, When they reply do this, App login (fill in yourself), Night
settings, Headphones → music, Unlock greeting). Tapping a template opens the editor
prefilled — nothing runs until Save.

Dev tools: duplicate flow, per-flow JSON view/copy/share, backup all flows
to `Download/Karakuri-backup.json`, share backup, restore (paste JSON,
replaces all), import flow(s) (paste JSON, adds), enable/disable all,
activity log with per-step results + timing + variables.

Keyboard: Done key, tap-outside, and scrolling all dismiss the keyboard
(including number pads); editor uses `adjustResize|stateHidden`.

## Flow JSON schema
```json
{
  "name": "HTTP health check", "description": "...", "author": "OniRyuk",
  "trigger": 5, "triggerVal": "30",
  "action": 10, "a1": "https://example.com", "a2": "GET",
  "actions": [
    {"action":10,"a1":"https://example.com","a2":"GET","a3":"RESP","cond":0,"condVal":""},
    {"action":0,"a1":"Site down","a2":"%RESP","a3":"","cond":7,"condVal":"RESP=ERROR"}
  ],
  "downloads": 0
}
```
Trigger/action/condition IDs are the `T_*` / `A_*` / `C_*` constants in
`Flow.java`. Legacy single-action JSON (`action`/`a1`/`a2`, no `actions`)
still imports; export writes both (legacy fields mirror step 1).
Backup format: `{"app":"Karakuri","version":2,"flows":[…]}`.

## Community
Karakuri's community: browse/import shared flows from the public repo
**OniRyuk/oni-automate-community** (`flows/*.json`, read via GitHub API, no
auth). Non-harmful only: shell, Termux, HTTP, run-flow, and ALL 3.0
UI/accessibility/notification/settings steps (action IDs 16+) plus
notification/settings triggers (11+) are blocked on share AND on import —
a shared flow must never tap, type, read screen/notifications, or flip
settings on someone else's phone. Flows mentioning passwords are blocked.
dangerous patterns are scanned in every step field, imports start disabled,
full preview (every step, full URL) before adding. Sharing opens a prefilled
GitHub new-file page in the browser (no token in the APK); submissions are
reviewed before merging — that review is the moderation gate. Author is just
a display name.

## Changelog
- 3.8 (2026-12-17): header candidate selection — with her chat open the
  standalone "Thread details" info button was picked as THE header while
  "Jane Marie Doe-Smith, Thread details" sat right there. Verify /
  open-conversation now evaluate EVERY header-area candidate, ignore
  control/descriptor-only labels (Back, Thread details, Audio/Video call,
  Active…), and take the best verification tier; wrong-person verdicts
  need a plausible person-name header that doesn't match. Failure messages
  name the best candidate + tier. Accessibility status now distinguishes
  bound/running vs enabled-but-dead (Android leaves it enabled-but-crashed
  after updates) vs off, on the home card, setup screen, inspector, and in
  engine error messages, with toggle off/on instructions.
- 3.7 (2026-12-17): header descriptor suffixes — retested with her
  chat already open; Messenger's header description is "Jane Marie
  Doe-Smith, Thread details", which 3.6 read as a group header
  ("Name, Thread details") and fail-safed (nothing typed/sent — the
  protection worked, the label parsing didn't). Header verification now
  strips known descriptor suffixes after a comma (Thread details,
  Connected, Active …, Works at …, Online, … ago, etc.) and compares
  the name part. Strictness kept: "Jane Smith, Thread details" still
  does NOT verify as "Jane Marie Doe-Smith", first-name-only still
  doesn't, and "Jane, Rachel" / "Name, Rachel Ward" are still groups
  (only known descriptors are stripped, never another person's name).
  JVM harness 19 cases ALL PASS.
- 3.6 (2026-12-17): verified conversation navigation — the user asked what
  happens if Messenger is already in the right person's messages, or in
  ANOTHER person's. Honest audit of 3.5: no header check existed; in the
  correct chat the probe could match the truncated header ("Jane Marie
  S…") and the tap step could tap the header itself (opens profile),
  then fail; in a wrong chat it usually failed at Search, but if the
  contact's name appeared in that thread it could jump straight to
  typing/sending to the wrong person. New steps: "Open conversation
  with… (verified)" — a state machine (CONVERSATION_CORRECT / WRONG /
  UNKNOWN / SEARCH / LIST / OTHER, logged every step): correct chat =
  stay, no search, no header tap; wrong/unknown/group chat = Back out
  and search, never type there; search/list = strong-match row tap only
  (first-name-only lookalikes never tapped; type full name + Down/Enter
  + tap fallback); profile = Message button if theirs, else Back.
  Header verification is truncation-aware (exact / "Jane Marie D…" /
  first+surname with ≤1 part missing verify; first-name-only and
  "Jane Smith" for "Jane Marie Doe-Smith" do NOT; group headers
  never verify; header read from the top strip only, so names inside
  message bubbles can't fake it). "Verify conversation is…" strict step
  runs before typing and again before sending — mismatch or unreadable
  header stops the flow, nothing sent, and clears an already-typed
  %MSG out of a wrong chat's composer. Person-name taps inside a
  conversation skip the header zone. Template rebuilt to 13 steps;
  saved message flows auto-migrate on load (template-like flows rebuilt
  around the new steps, hand-built ones get Verify steps inserted;
  contact + message + reply suffix preserved). JVM harness: header
  tiers / group / state machine / migration ALL PASS.
- 3.5 (2026-12-17): Type intent is context-aware — 3.4's blank-target
  composer-first Type regressed search typing: a saved flow types
  the contact name with a blank target, Messenger search was open with
  "Ask Meta AI or search" as the only editable, and step 6 failed
  "Couldn't find a message box". Now: explicit desc:Search types into
  search (label detection includes "Ask Meta AI or search"), explicit
  desc:Message or a blank-target %MSG step types ONLY into the composer
  and refuses/waits on a search-only screen (message never goes into
  search), blank/generic Type uses the composer when one exists (both
  present = composer, never search) else the search field when it is
  the sole editable / search UI is open. Saved message flows are
  auto-migrated on load: blank contact-name Type -> desc:Search, blank
  %MSG Type -> desc:Message, values preserved, persisted + logged once.
  Empty-search screen (Back + Recent searches) counts as search open.
  JVM harness: intent/decision/migration ALL PASS.
- 3.4 (2026-12-17): Type step is self-sufficient — a 3.3 test run got
  into the conversation, then Step 11 failed "No text field is focused"
  because the composer tap hadn't focused it and Type gave up. Type now
  resolves its field across all windows (blank target = composer first:
  Message/Aa label or bottom-most non-search editable, ranked by pure
  Match.composerScore), taps/focuses it with retries (hide keyboard so
  the tap isn't eaten by keys, re-resolve, tap, poll for focus), taps a
  non-editable Message/Aa label first if that's all Messenger exposes,
  verifies the text stuck, paste fallback. Clear step same treatment.
  Type/clear failures list editable candidates (hint/desc/bounds).
  Saved flows work as-is; template already taps the composer before Type.
- 3.3 (2026-12-17): state-aware message flow — Messenger left on search
  results by a previous run has no desc "Search" to tap (query field with
  Back / Clear query / Ask Meta AI), so step 5 failed. Tap/wait/type for
  Search now detect the already-open search field and skip/use it; type
  into desc:Search falls back to the open query/focused/top editable
  (never the composer), desc:Message falls back to Aa/bottom composer,
  Send matches "Send message". Template probes for the contact first
  (optional wait "any?" sets %FOUND without stopping) and jumps straight
  to tapping the person if already visible — works from Messenger home,
  search results, or chat list. Saved flows work as-is (engine fix);
  re-adding the template gets the probe/jump steps. Editor no longer
  wipes wait-text match mode or rewrites "hide keyboard" to Back.
  Keyboard steps (user-suggested): Press key Enter/Search/Send/Done/Tab/
  next-field/Delete/Select-all/arrows (ACTION_IME_ENTER first, dispatched
  key event fallback, flagRequestFilterKeyEvents set). Message template
  is keyboard-first hybrid: type contact -> Down -> Enter -> verify
  composer appeared -> type message -> Enter -> tap Send only if still
  visible; tap-contact fallback if Down+Enter doesn't open the result
  (Messenger may ignore DPAD in touch mode). Enter submits a field; it
  doesn't choose a result by itself, hence verify + fallback. Saved
  flows: engine state fixes apply as-is; re-add template for keyboard path.
- 3.2 (2026-12-17): contact-result matching fix — search ALL accessibility
  windows (app windows first, keyboard/IME excluded) instead of only
  getRootInActiveWindow(), which can be the keyboard while Messenger
  results are on screen; text/desc/any matching checks BOTH node text and
  content description (Litho rows expose labels as row descriptions);
  smart name fallbacks (full -> first+last -> all tokens -> first name,
  logged when used); keyboard auto-hidden during wait/tap polling and a
  "hide keyboard" global step in the message template; tap polling ~8s;
  tap/wait failures list top on-screen labels for debugging.
- 3.1 (2026-12-17): message-flow fix — tap/wait matching excludes editable
  fields and ranks clickable results first (tap-text was matching the typed
  contact name inside Messenger's search bar and tapping it instead of the
  person); Type refuses to put a message into a Search field; template waits
  for Search/contact/composer; placeholder validation dialog before Test/run;
  UI step failures stop the flow with step # + reason in log/toast/notification;
  tap retries; accessibility enabled-but-not-bound detection.
- 3.0 (2026-12-17): Accessibility UI automation (tap/type/scroll/wait/read
  in other apps, Screen inspector), notification listener (wait-for-reply +
  notification trigger), settings triggers (Bluetooth/airplane/DND/
  headphones/unlock), settings actions (toggles/brightness/timeout/Settings
  pages), jump-to-step branching, message+reply and login templates,
  grouped step picker, community safety extended to all new steps/triggers.
- 2.1 (2026-12-17): background open-app/URL via full-screen intent (Android BAL block fix — flow fired at 10:53 but launch was BAL_BLOCKed); exact-alarm backup + 15-min catch-up for time triggers; Next-fire line on time flow cards; unrestricted-battery prompt.
- 2.0 (2026-12-17): multi-step flows, variables + templating, per-step
  conditions, delay, HTTP, clipboard, volume, TTS, run-flow, DND;
  Wi-Fi/screen/app-open triggers; 16 templates incl. 4 dev templates;
  dev tools (JSON, duplicate, backup/restore/import, enable/disable all,
  detailed log); keyboard-dismiss fix + TimePicker; community safety
  extended to HTTP/run-flow.
- 1.1: renamed Oni Automate → Karakuri.
- 1.0: single-action flows, 3 templates, community browse/share.
