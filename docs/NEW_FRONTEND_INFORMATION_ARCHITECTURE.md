# NEW FRONTEND INFORMATION ARCHITECTURE — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** Audit fact: v0.65 already has a disciplined 4-tab shell with route ownership and no dead ends. This document **keeps the sound skeleton, fixes the duplications (F2/F3/F7), adds the onboarding layer, and defines one canonical home per feature**.

## 1. Navigation structure (bottom navigation decision)

**Decision: 4 top-level tabs — Home · Family · Location · Settings — plus the bell (`notifications`, tab-less) and the immersive session flow.**
Rejected: a Support tab (support is a *journey*, entered from Home/member context, not a browsing destination), an Activity tab (activity is local-first and lives in Home's session feed + the center), a 5th/6th tab (the audit shows every one of the prompt's 6 candidate destinations is reachable in ≤1 tap from the 4 tabs; adding tabs only shrinks targets for elders).

Every nested screen has: a clear parent (owning tab), a title in the top bar, a back arrow, an entry condition, and an exit condition (state-driven, never just "button pressed" — `goRoute` ownership + fallback rules as-is, plus the target `WorkflowValidator`).

## 2. Navigation tree (target)

```mermaid
flowchart TD
  APP[APP] --> OB[ONBOARDING once]
  OB --> W[Welcome] --> R[Role emphasis] --> AG[Sign in / create]
  APP --> AUTH[AUTHGATE while signed out]
  AUTH --> H
  APP --> H[HOME tab]
  H --> HS[home/sessions Feed]
  HS --> HD[home/sessions/{id} Detail]
  H --> HF[home/session-flow/{id} Immersive flow → LIVE]
  APP --> F[FAMILY tab]
  F --> FD[family/{relId} Member detail]
  F --> A[add Chooser]
  A --> AF[add/family] & AG2[add/guest] --> AP[add/progress]
  A --> AS[add/scan] --> AP
  AP --> AZ[add/permissions Wizard host]
  APP --> T[LOCATION tab]
  T --> TD[tracking/{relId} Details]
  TD --> TH[tracking/{relId}/history History]
  T --> TP[tracking/places My places]
  APP --> S[SETTINGS tab]
  S --> SET[settings/* dialogs: account, privacy, language, appearance]
  APP -.bell.-> N[notifications Center]
```

Route table is the audited one (18 routes) **plus** `onboarding/welcome`, `onboarding/role` (2 new). No route strings change for existing destinations (deep-link stability — old notification log entries keep resolving).

## 3. Feature placement matrix (one canonical home each)

| Feature | Canonical location | Entry action | Destination | Backend module |
|---|---|---|---|---|
| Ask for help | Home primary card (+ Member detail action) | Ask button (review sheet) | request status → LIVE | Session |
| Give help (consent) | Home consent hero + immersive flow | Allow & set up | sequential windows → LIVE | Session |
| Live session surface | ONE `SessionLiveSurface` composable (target) used by Home, Session detail, Flow LIVE window | — | — | Session/Signaling |
| Pair new phone | Family tab → Add button → chooser | Add a new phone | QR/scan → member detail | Pairing |
| Manage family/guests | Family tab + Member detail | row tap | revoke/remove/expire with confirm | Relationship |
| Live location view | Location tab (map + chips) | chip select / details | map → details → external maps | LiveLocation/LocationAuthz |
| My sharing control | Location tab → My sharing card (single surface — Settings only LINKS) | scope picker | checklist → active chip | LocationAuthz |
| Places & alerts | Location tab → My places | add place | place active | PlaceAlert |
| History | Member detail → Journey history (entry point exists IFF WITH_HISTORY) | day chips | movement summary | LocationHistory |
| Notifications | Bell → center (local-first) | row tap | deep-link matrix | Notification |
| Privacy / consents | Settings → Privacy (list of what is being shared + wizard links) | review | revoke surfaces | Authorization |
| Account & deletion | Settings → Account | sign-out / delete account | AuthGate | Deletion |
| Onboarding | first-launch subtree (once) | role emphasis | guided pairing | — |

Contextual shortcuts allowed (e.g. Home status tile → Family) but they **navigate to the canonical destination** — never re-implement it (fixes F7).

## 4. Screen-by-screen specification (15 fields; condensed format)

Fields: Name · Purpose · Users · Entry · Info displayed · Primary action · Secondary · Backend op · Required state · Loading · Empty · Error · Success · Back · Next.

1. **OnboardingWelcome** — introduce value; all; first launch; 3 slides + language selector; primary: Continue; secondary: skip (sets flag); no backend; loading/empty/error n-a; success → Role; back → none (first); next: Role.
2. **OnboardingRole** — set Home emphasis + density tier; all; after welcome; two big role cards + "you can do both later" note; primary: Continue → HOME (flag set); back: Welcome; next: Home empty state.
3. **AuthGate** — sign in/out; all; on signed-out; Google + email modes; primary: Google one-tap; secondary: email/signup/reset; backend: Auth; error: friendly map; back: n-a; next: Home.
4. **Home** — "what is happening to me now" hub: consent hero (if incoming ask), live session card (if ACTIVE own side), family status grid (connections, sharing, places, setup count), recent session feed; entry: tab root / deep links; primary: the ONE most important pending action (ask incoming → Allow; else Ask-for-help if supporter; else Connect family); secondary: tiles → tabs/wizard; backend: HomeViewModel listener set; loading: skeleton; empty: guided "connect your family"; error: retry row; back: n-a (root); next: per matrix.
5. **SessionsFeed (`home/sessions`)** — open + just-ended lists; entry: Home "see all"; rows → detail; empty: honest; back: Home. *(stays — but stops re-hosting live surfaces (F3): rows become status-only; live hosting moves to SessionLiveSurface embedded ONCE per screen)*
6. **SessionDetail (`home/sessions/{id}`)** — one session's full truth: facts, deadlines, endedBy classification, live surface (if ACTIVE), actions (approve/deny/end/watch/cancel); cold deep-link → one-shot `getSession` fill; error: "session not found" terminal panel; back: feed; next: matrix.
7. **SessionFlow (`home/session-flow/{id}`, immersive)** — the sequential consent+permission journey (windows: consent → notif → assist → battery → projection → LIVE); auto-advance on ON_RESUME (target: replaces the 1.2 s poll with event-driven checks — F11); the LIVE window reuses `SessionLiveSurface` (F3 fix); own banner slot (F8 fix); exit: back arrow = leave flow (session survives); next: summary after end.
8. **SessionLiveSurface (target component, not a route)** — the ONE implementation of live-session UI (helper view with gestures / recipient card with self-preview, assist truth, stop/end always visible) consumed by Home, Detail, Flow.
9. **Family tab** — list of active relations (presence chips, kind badges, guest countdown) + past (dimmed) + Add CTA; empty: pairing explainer; rows → member detail.
10. **MemberDetail (`family/{relId}`)** — connection facts, nickname (local), support actions (Ask — hidden for guest-owner direction), location entry, revoke/remove-guest with confirm + typed confirm for revoke; re-pair affordance on dead links; backend: shared HomeViewModel reads + PairingRepo ops; next: matrix. *(file moves to `ui/family/` — F6)*
11. **Add chooser / Family code / Guest code / Progress / Scan / Permissions** — the pairing FSM screens (as-is; claim call swaps to Worker `/claim` target — same UI, new error codes).
12. **Location tab** — the map experience: `LiveLocationWatcher` (ONE shared composable — F2 fix) feeding member chips + `TrackingMap` (osmdroid), My-sharing card (`LocationSharingControls` canonical home), details/places buttons; empty family CTA; error: keyed retry composable.
13. **TrackingDetail (`tracking/{relId}`)** — read-only counterpart location facts + history entry (IFF WITH_HISTORY) + external-maps intent; uses the shared watcher (F2).
14. **History (`tracking/{relId}/history`)** — day chips (7 days), bounded reads, journey summary via MovementClassifier, owner delete; empty day: honest.
15. **Places (`tracking/places`)** — CRUD dialogs with radius/cooldown/arrive-depart; cap-20 note; highlight-on-deep-link (target small polish).
16. **Notifications center** — local log only (zero Firestore); filters, mark-read, clear-with-confirm; row tap → deep-link matrix.
17. **Settings** — Account (profile, sign-out last, **delete account target**), Devices (LINK to Family — embed removed, F7), Privacy (what-is-shared list + wizard links + rules link), Preferences (theme, language target: no `recreate()` flash — F9 fix via `AppCompatDelegate`-style per-activity locale apply already used for notifiers, test-notification), About.
18. **AuthGate (again) / terminal state panels** — every terminal outcome (EXPIRED/DENIED/CANCELLED/DENIED projection) shows a dedicated explanation + one next action (re-ask / back / view summary) — no dead ends.

## 5. Workflow gating (the "workflow engine", proportionate version)

- A pure `WorkflowValidator` object (unit-testable, NotifCenter-style): maps (current UiState + requested destination) → allow | redirect(target) — e.g. `session-flow/{id}` deep link with session already ENDED → redirect `home/sessions/{id}` (summary); `tracking/{relId}` with revoked rel → redirect Family; history entry with no WITH_HISTORY → hidden, not blocked.
- `goRoute` keeps tab ownership + Home fallback (as-is, tested).
- Deep links validated BEFORE navigation (DeepLinks bus → validator → goRoute).
- The engine is deliberately SMALL: the backend already owns state; the validator only prevents cosmetic route jumps. (ADR-08 — devil's advocate considered a bigger coordinator and rejected it: it would duplicate HomeViewModel's truth.)

## 6. State-flow architecture (per screen)

| Screen | Source of truth | Scope |
|---|---|---|
| Home / Family / Feed / Detail / Flow | shared `HomeViewModel` (ONE listener set) | app session |
| Add subtree | `AddViewModel` (pairing FSM) | pairing flow |
| Location surfaces | `LiveLocationWatcher` (ONE composable) + `LocationSharingPrefs` | screen |
| Places/History | one-shot reads | screen |
| Live session | `ScreenShareEngine` state machine | process |

No screen invents state: every status chip renders a field that Firestore wrote (or engine derived, labeled as such).

## 7. Accessibility & localization contracts (summary — full rules in NEW_UI_DESIGN_SYSTEM.md)
- Bangla default; 15 locales; RTL (ar/ur) verified layout rules; text never color-alone.
- Minimum 48 dp targets (target: 56 dp on primary actions in the senior density tier), `contentDescription` on every control, gesture overlay labeled as non-TalkBack-accessible (documented limitation, unchanged this phase).
- Long strings must wrap, never truncate (density tiers sized for the longest locale — de).
