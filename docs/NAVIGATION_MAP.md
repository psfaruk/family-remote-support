# NAVIGATION_MAP — Target Hierarchy (Master-Plan PART 3)

> Status: **v0.57.0 (§104): TAB 2 IS FAMILY NOW.** The four tabs are
> Home · Family · Tracking · Settings. The family list is the Family TAB
> ROOT (route `family`), always first under the tab; member detail lives at
> `family/{relId}`; the pairing chooser (`add`) and its flow (`add/family`,
> `add/guest`, `add/scan`, `add/progress`, `add/permissions`) are NESTED in
> the Family tab behind the list's "Add a new phone" button. `home/family`
> and `home/family/{relId}` are REMOVED — one thing, one place. goRoute no
> longer cross-pushes: a nested route first switches to its OWNING tab,
> then pushes onto that tab's stack (the lit tab always tells the truth).
> Earlier: M2 shell, M3 screens, M4 nested home subtree + settings
> partitions, M5 tracking subtree (all on Navigation-Compose, Decision C3,
> crossfade 120 ms, saveState/restoreState).

## 1. Decision C1/C2 — primary tabs (exactly four, per master instruction)

| # | Instruction name | Current label | Change | Icon |
|---|---|---|---|---|
| 1 | **Home** | Home | keep | `Icons.Filled.Home` |
| 2 | **Family** (v0.57.0 §104) | Family | was "Add Device" (v0.30–v0.56); the list is the tab root now | `Icons.Filled.Person` |
| 3 | **Tracking** | Tracking | keep | `Icons.Filled.LocationOn` |
| 4 | **Settings** | Settings | keep | `Icons.Filled.Settings` |

"Folder / sub-file" wording in the instruction = the nested hierarchy below; no fake
file-manager UI. Devices and Sessions are **nested screens and Home sections**, never extra
tabs (conflict C2 resolved in favor of PART 3 "exactly four"). The v0.57 rename follows
the M2 rename mechanics: `nav_family` added in all 15 locales; `nav_add_device` stays
(the pairing-chooser screen title).

## 2. Route tree (target)

```
RootShell (Scaffold: AppTopBar + NavHost + BottomNav, tab state saved/restored)
│   Top bar: app title (localized) · presence chip · bell → notifications (badge = unread)
├── auth (when signed out) → AuthGate (login/sign-up/reset)          [no bottom bar]
├── Tab HOME (v0.57.0 §104: the SESSION surface only)
│   ├── home                      dashboard: greeting, connection summary, sharing
│   │                             status, security warnings (real data only),
│   │                             session activity; the status grid's family tile
│   │                             switches to the FAMILY tab (v0.57.0)
│   ├── home/sessions             ✅ Recent activity (open sessions + last-finished;
│   │                             each row a route link — full history list needs a bounded
│   │                             query + composite index, deliberately deferred)
│   │   └── home/sessions/{id}    ✅ Session detail (status, duration, ended-by; LIVE
│   │                             while the root watch holds it, else one-shot getSession)
│   └── home/session-flow/{id}    ✅ v0.53.0: full-screen sequential permission flow
├── Tab FAMILY (✅ v0.57.0 §104 — the family list IS the tab root)
│   ├── family                    ✅ FamilyTab: linked-phones list (always first, never a
│   │                             card that appears on pairing) + past links (dimmed)
│   │                             + "Add a new phone" button. Renders from the ONE shared
│   │                             HomeViewModel listener set (§75: no new listeners).
│   │   └── family/{relId}        ✅ Member Details: connection status, kind/guest window,
│   │                             available support actions (ask both ways — v0.54.0;
│   │                             family revoke / guest remove). Moved from
│   │                             home/family/{relId} (v0.57.0: one thing, one place).
│   ├── add                       ✅ v0.57.0 PairingChooserScreen (NESTED, one tap from
│   │                             the list; was a whole tab root in v0.54–v0.56):
│   │                             explainer + family card + guest card + scan + legend
│   ├── add/family                explain permanent pairing → generate QR (5-min TTL) / show code
│   │                             · "Scan a code instead" (this device joins)
│   ├── add/guest                 explain temporary session → scope+duration → create/scan
│   ├── add/scan                  QR scanner (CameraX + ML Kit) + manual 12-digit code entry
│   ├── add/progress              pairing progress / role preview / success·failure·expired
│   └── add/permissions           "what needs separate setup" wizard hand-off
├── Tab TRACKING (✅ M5, v0.33.0/52)
│   ├── tracking                  ✅ M5: osmdroid map + authorized markers + device selector sheet
│   │                             + freshness (live/stale/offline) + own-sharing consent card
│   │                             + loading/permission-denied/error/empty states
│   ├── tracking/{relId}          ✅ M5: Location Details: last update time, accuracy, staleness,
│   │                             sharing on/off (counterpart read-only), open-in-maps action
│   ├── tracking/{relId}/history  (WIP placeholder — later wave)
│   └── tracking/places           (WIP placeholder — later wave)
├── Tab SETTINGS
│   ├── settings                  ✅ Pre-M10 (v0.35.0): the Owner's FIVE-partition grouped
│   │                             list, top-to-bottom (Account · Device Management ·
│   │                             Privacy & Security · Preferences · About & session);
│   │                             language became a one-row picker dialog, Sign-out is
│   │                             the red-outlined last row of About & session
│   ├── settings/account          (grouped-list form ships; sub-ROUTE = later wave)
│   ├── settings/appearance       (theme rows inside the Preferences partition;
│   │                             language = ONE row opening a capped+scrollable dialog)
│   ├── settings/devices          ✅ as an ENTRY: routes into the FAMILY tab root (v0.57.0 —
│   │                             was home/family); registry list stays here;
│   │                             remote-assist status tile joined it (v0.35.0)
│   ├── settings/location         ✅ M5 REAL: sharing toggle + 30 s/1 min/5 min interval rows
│   │                             — v0.35.0: these rows live in the Privacy & Security
│   │                             partition (with guest, wizard, privacy, rules)
│   ├── settings/remote           (dissolved v0.35.0: notif toggle + test probe moved to
│   │                             Preferences; assist status to Device Management)
│   ├── settings/guest            ✅ as an ENTRY: routes into the FAMILY tab root (guest
│   │                             links with countdowns/removal live there); a row inside
│   │                             Privacy & Security
│   ├── settings/security         (dissolved v0.35.0: permission wizard row lives inside
│   │                             Privacy & Security)
│   ├── settings/notifications    per-category toggles (real ones only — M8)
│   └── settings/about            (About dialog + policy shortcuts; v0.35.0 the card is
│                                 "About & session" and carries the red-outlined Sign-out)
└── notifications                 header bell target: real events (pairing, status change,
                                  sharing on/off, session start/end, permission attention)
                                  [no fabricated notifications]
```

v0.57.0 route-rule delta: `home/family` and `home/family/{relId}` are GONE — the family
list has exactly one permanent address: the `family` tab root. NotifCenter's pairing /
relationship / presence rows route to `family` / `family/{relId}`. And `goRoute` no longer
cross-pushes: a nested route first switches to its OWNING tab (saveState/restoreState),
then pushes onto that tab's stack — a family screen never renders above a foreign tab's
stack, and the lit tab always tells the truth about what is on screen.

## 3. Back-stack & state rules

- Bottom tabs use `saveState/restoreState` semantics; the NESTED stack is preserved on tab
  switches. Pre-M10 (v0.35.0) delta: the five TOP-LEVEL surfaces deliberately open at
  scroll-TOP on every entry (`ShellTabColumn(topOnReentry = true)` — a non-saveable scroll
  state): the Owner reported bell→Settings landing mid-page ("ফাংশন গুলো নিচে পড়ে যায়")
  because the restored `rememberScrollState` dropped them deep in the old 4–5-screen
  Settings page. Nested detail routes still restore their saved scroll on system back.
- Detail routes pop with system back; overlays that are *modal by nature* (QR scanner,
  consent, role preview, permission wizard, doc overlay) remain dialogs/bottom sheets so the
  back key dismisses them without leaving the flow.
- Cold-start from a session notification deep-opens the active-session surface (existing
  `SessionUiBus.fullscreen` + intent path, `MainActivity.kt:126-131`) and must survive the
  nav migration (W1 gate).
- No unexpected tab resets on config change/process death: `rememberSaveable` → SavedStateHandle.
- Deep links: none in v1 beyond the FCM cold-start path (documented).

## 4. Transitions & motion

Crossfade ≤150 ms between tabs; forward slide ≈200 ms for nested routes (respect
`Animator.durationScale`/reduced-motion); no animation may imply success before the backend
confirms it (UI_UX doc §12 rule stands).

## 5. Empty / loading / error / permission states (mandatory per route)

Every route defines: loading (skeleton or spinner), empty (friendly + primary action,
e.g., Home with no devices → "Add Device" CTA), error (localized + retry, reusing
`describeFirestoreError` mapping incl. `err_quota`), permission-denied (explain purpose +
system-settings hand-off). These states are design-system components (`ui/components/States.kt`),
not per-screen ad-hoc UI.

## 6. Rename mechanics — ✅ EXECUTED in M2 (v0.30.0/49)

`nav_phone → nav_add_device`, `nav_location → nav_tracking` in all 15 locale files (old keys
removed); bottom-bar labels + the two Home quick-action labels updated together; the 7 copy
strings that pointed users to the old "Phone" tab (hint_requested/active/helping,
msg_allow_ok, feed_in_progress, devices_info, devices_empty_hint) had their tab name fixed
per locale in the same push. No database/rule impact.
