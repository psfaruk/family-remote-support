# FRONTEND–BACKEND MAPPING — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** The as-is traceability matrix is `CURRENT_STATE_AUDIT.md` §3; this document is the TARGET contract for every UI action that changes or gates state. Doctrine: **the frontend renders backend state; it never fabricates a success that Firestore did not write.**

## 1. Action contract table (target)

| UI component | User action | Workflow event | ViewModel / use-case | Repository → backend module | DB operation | Authorization check (final) | Result state → destination |
|---|---|---|---|---|---|---|---|
| AuthGate buttons | sign in / create | account ready | AuthGate (compose) | Firebase Auth | — | Firebase Auth | signed-in → Home |
| OnboardingRole card | choose emphasis | onboarding done (local) | local pref | — | — | — | Home with emphasis |
| PairScreen "Create code" | create invitation | pairing PENDING | AddViewModel | PairingRepo → Pairing | invitation create (hash-only target) | rules: inviter-only, TTL | QR screen (countdown) |
| ScanScreen "Redeem" | claim code | claim valid → relationship ACTIVE | AddViewModel | PairingRepo → **Worker `/claim`** (target) | SA tx: invite→PAIRED + rel create | Worker: hash + rate limits + TTL | RedeemedCard → wizard |
| PairScreen "Cancel" | cancel | invitation CANCELLED | AddViewModel | PairingRepo → Pairing | status update | rules: inviter diff-fence | chooser |
| MemberDetail "Revoke" (typed confirm) | revoke family | relationship REVOKED | HomeViewModel | PairingRepo → Relationship | rel update (+ pair sessions ENDED) | rules: participant | Family (row dims) |
| MemberDetail "Remove guest" | remove guest | relationship deleted | HomeViewModel | PairingRepo → Relationship | delete | rules: guest + participant | Family |
| Home / MemberDetail "Ask for help" | send request | session REQUESTED | HomeViewModel | SessionRepo → Session | create | rules: direction, rel ACTIVE, guest window, deadline | request status screen |
| Consent hero / flow window 1 "Allow & set up" | grant consent | session ACTIVE | HomeViewModel | SessionRepo → Session | status + sessionEndsAt | rules: recipient-only, deadline, ≤20 m, guest cap | sequential permission windows |
| Flow window 1 "Deny" | deny | session DENIED | HomeViewModel | SessionRepo → Session | status update | rules: recipient | Home with honest feedback |
| Notification shade "Deny" | deny (outside app) | session DENIED | SessionActionReceiver | SessionRepo → Session | status update | rules: recipient (same path!) | Home |
| Request status "Cancel ask" | cancel | session CANCELLED | HomeViewModel | SessionRepo → Session | status update | rules: helper | Home |
| Live surfaces "End session" (confirm) | end | session ENDED + endedBy | HomeViewModel | SessionRepo → Session | status update | rules: either participant | summary screen |
| (time) sweep | — | zombie EXPIRED/ENDED(timeout) | — | Worker `/sweep` → Session | status update | SA + status check | listeners → UI reacts |
| (time) guest expiry | — | relationship EXPIRED | — | Worker `/sweep` → Relationship | status update | SA + window check | listeners → row dims |
| Flow window "Start sharing" | media projection | engine recipient start | ScreenShareService → Engine | SignalingRepo → Signaling | signal offers | Android projection consent + rules ACTIVE-only | LIVE window |
| Helper "Watch screen" | view | engine helper start | HomeViewModel (surface) | SignalingRepo + Engine | watch + offer signals | rules: participant + ACTIVE | LIVE view |
| Remote gesture overlay | touch cmd | cmd via data channel | Engine | SignalingRepo → Remote Control | signal cmd/cmdack | epoch + ≤15 s + ≤25/s + caps | injected gesture (or dropped + banner) |
| LocationSharingControls "scope picker" | grant location | authz created | — | LocationAuthzRepo → LocationAuthz | create/fenced update | rules: owner-only, scope coupling | checklist |
| Checklist "Start sharing" | start FGS | SHARING | — | LiveLocationRepo + LocationShareService → LiveLocation | fix writes (+history) | Android FINE (this moment) + service gates | ACTIVE chip on map |
| My sharing "Stop" | stop | OFF (+authz revoked/expired) | — | LiveLocationRepo stop → LocationAuthz | live doc delete + revoke | rules: owner | idle card |
| (time) retention expiry | — | history invisible → purged | — | Worker `/purge` → LocationHistory | delete ≤200 | rules already deny reads | — |
| Places dialogs | CRUD place | place ACTIVE/DRAFT | — | PlaceAlertRepo → PlaceAlert | create/update/delete | rules: owner + bounds | places list |
| (geofence) | enter/exit | alert emitted | PlaceAlertEngine | local notification | — | engine hysteresis + cooldown | tray → deep link `tracking/places` |
| Bell / tray tap | open | navigation only | NotifCenter.notifRouteFor | DeepLinks bus | — | `isResolvable` + WorkflowValidator | correct screen (never consent) |
| Settings "Sign out" | sign out | full teardown | RootShell | stop sharing → services stop → presence/token delete → local clears (target: + history log + nicknames, B12) | many | own-only | AuthGate |
| Settings "Delete account" (typed confirm) | delete | deletion requested → cascade | — | Worker `/deleteAccount` after 24 h grace | cascade own docs | ID token + marker | AuthGate + explanation |

## 2. Loading / empty / error / success discipline (per row above)
- **Loading:** skeletons (States components); never a spinner over a full screen for listener-backed surfaces (they render last-known + freshness).
- **Empty:** honest + one next action (e.g. "Connect your family").
- **Error:** `PERMISSION_DENIED` → stay + panel; network → retry row; Worker 410/409/429 → error-code strings (`NEW_BACKEND_ARCHITECTURE.md` §6).
- **Success:** navigation to the canonical destination in column 8 — and NO optimistic UI: buttons disable, then re-enable on the state flip (the listener confirms), never before.

## 3. Error-code → string → UI behavior table
See `NEW_BACKEND_ARCHITECTURE.md` §6 (codes: PERMISSION_DENIED, UNAVAILABLE, 410 EXPIRED, 409 CLAIMED, 429 RATE, deadline-passed). New strings required for onboarding, claim errors, deletion confirm — all added to all 15 locale files at once (l10n discipline: full-key parity per commit).

## 4. What the frontend may NEVER do (red lines, from the Master Prompt)
- Write a session status the rules did not accept (it would fail anyway — and must not be *simulated*).
- Combine screen-share and location consents into one dialog.
- Label an old coordinate LIVE, a dead relationship ACTIVE, or a delivery-pending push as delivered.
- Navigate to a route the WorkflowValidator rejected (deep links fall back, they never crash through).
- Hide an active sharing indicator to "clean up" the UI.

## 5. Data-flow diagram (write path example: "Allow & set up")

```mermaid
sequenceDiagram
  participant UI as Flow window 1
  participant VM as HomeViewModel
  participant SR as SessionRepo
  participant FS as Firestore rules
  participant WK as Worker /notify
  participant F as FCM → helper phone
  UI->>VM: allow(sessionId)
  VM->>SR: grantSession
  SR->>FS: update status=ACTIVE, sessionEndsAt (participant+deadline fenced)
  FS-->>SR: ok
  SR->>WK: notify(answered) [id-token, idempotent]
  WK->>FS: re-check session server-side
  WK->>F: data push (helper)
  FS-->>VM: listener flip → windows advance (permission checks → projection → LIVE)
```

## 6. Devil's advocate
- *"The table lists SessionActionReceiver shade Deny going through the same repo path — is that a shortcut?"* It is deliberately the same path: one code path for consent writes, wherever the button lives (in-app, shade, notification). Notification tap = navigation only; consent still requires the rules-checked write. This is the strongest possible reading of "never treat a tap as consent".
