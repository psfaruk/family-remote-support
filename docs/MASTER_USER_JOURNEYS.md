# MASTER USER JOURNEYS — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** Every journey is written A→B→C→D with mandatory steps (M), optional steps (O), permission timing (Android permissions requested ONLY at the step that needs them), interruption/resume, and failure/alternative destinations. Deep-link destinations are the tested `notifRouteFor` map (19 event types) plus the onboarding additions.

## 1. First installation journey (NEW)

```
APP_OPEN → WELCOME → ROLE_EMPHASIS → SIGN_IN/CREATE_ACCOUNT → (HOME_FIRST) → GUIDED_PAIRING → HOME
```

| Step | M/O | Screen | What happens |
|---|---|---|---|
| APP_OPEN | M | Splash | ServerClock bootstrap; local notif log loads |
| WELCOME | M | `onboarding/welcome` (NEW) | 3 value slides, Bangla default, no permission asked |
| ROLE_EMPHASIS | M | `onboarding/role` (NEW) | "Who will you mostly be?" — Supported person / Supporting family. Sets Home emphasis + typography density tier only; changes NOTHING about permissions |
| SIGN_IN/CREATE_ACCOUNT | M | AuthGate | Google one-tap or email; friendly error map (as-is) |
| HOME_FIRST | M | Home | Honest empty state with ONE primary action: "Connect your family" → GUIDED_PAIRING; status grid shows "pair a phone first" |
| GUIDED_PAIRING | O | `add` flow | The supported person's phone shows the QR (inviter); the supporter scans — or vice versa (role-free, as pairing is direction-free) |

Permissions: NONE are requested in onboarding (Android-permission matrix doctrine — ask at feature start, never at install).
Interruption/resume: role + welcome are `rememberSaveable` + persisted "onboarding complete" flag; returning users with the flag go straight HOME; a user interrupted at SIGN_IN resumes there (AuthGate persists).
**Returning user:** APP_OPEN → HOME directly (flag set) — zero extra taps.

## 2. Family connection journey (pairing)

```
FAMILY → ADD_DEVICE → CONNECTION_TYPE (family|guest) → QR/CODE → OTHER_DEVICE_CLAIM → CONNECTION_SUCCESS → MEMBER_DETAIL
```

- FAMILY (tab) → "Add a new phone" → ADD_DEVICE (chooser: family = permanent, guest = ≤2 h helper; plain-language difference shown, kind badges).
- Inviter: `add/family|guest` → QR plate + code + 5-min countdown (TTL) → waits (PENDING).
- Other device: `add/scan` (camera QR or manual code) → role preview dialog → **claim** (target: Worker `/claim`; as-is: atomic client tx) → CONNECTION_SUCCESS (RedeemedCard) → permissions wizard (only for the joining device) → MEMBER_DETAIL for both sides via relationship listeners.
- **A successful pairing NEVER implies screen or location access** — MEMBER_DETAIL shows both consent surfaces as separate, explicitly-off switches ("Screen help needs asking each time", "Location sharing needs your explicit scope").
- Branches: CANCELLED (inviter cancels → chooser), EXPIRED (countdown ends → honest re-create), CLAIMED conflict (409 → re-create), rate-limited (429 → wait), network (retry row).
- Guest: window badge shows the countdown on MEMBER_DETAIL and Family rows; expiry dims the row (and, target, the Worker flips the label ≤15 min).

```mermaid
flowchart TD
  A[FAMILY tab] --> B[Add device chooser]
  B -->|family| C1[QR + code 5 min]
  B -->|guest| C2[QR + code 5 min + window note]
  C1 & C2 --> D{claimed in time?}
  D -- no, TTL --> E1[EXPIRED → re-create]
  D -- inviter cancels --> E2[CANCELLED → chooser]
  D -- yes: Worker claim validates hash --> F[Relationship ACTIVE]
  F --> G[Member detail both sides]
  G --> H{guest?}
  H -- yes, window passes --> I[EXPIRED dimmed row]
  H -- family forever until revoke --> J[REVOKED only via explicit confirm]
```

## 3. Ask-for-help journey (supporter side)

```
HOME/MEMBER_DETAIL → SELECT_MEMBER → ASK (review request) → REQUEST_SENT → (recipient decides) → LIVE_SUPPORT or outcome
```

- Entry: Home "Ask for help" (family list is right there) or MEMBER_DETAIL → Ask.
- REVIEW_REQUEST: who (nickname+device+model), what (screen view + optional touch), duration (≤15 min), what the recipient will see. Send.
- REQUEST_SENT: request status screen (honest pending state + cancel).
- Outcomes with destinations: recipient offline (notification queued — FCM; request expires in 4 min → EXPIRED terminal screen → re-ask); DENIED → terminal state + explanation; CANCELLED (own) → back; granted → permission flow on the OTHER side, helper waits → LIVE_SUPPORT; network fail mid-ask → zombie cleanup (≤4 rounds) + retry; WebRTC fail → diag sheet + view-only fallback attempt; revoked mid-session → ENDED+endedBy visible; either side ends → summary.

## 4. Give-help journey (recipient/elder side)

```
INCOMING_REQUEST (tray push / Home consent hero) → REQUEST_DETAILS → APPROVE → PERMISSION_FLOW (sequential) → LIVE_SUPPORT
```

- INCOMING: FCM push tap → `home/session-flow/{id}` (immersive); or the Home consent hero (app open). Banner suppressed during flow (F8) is FIXED: the flow shows its own banner slot.
- REQUEST_DETAILS (window 1 of the flow): who is asking, what they will see, whether touch control will be enabled, how to stop — then Allow / Deny. **No consent by notification tap** (shade actions route through the same rules-checked calls).
- APPROVE → PERMISSION_FLOW windows: notifications (if POST_NOTIFICATIONS missing) → assist (optional: "allow guiding taps" — skippable = view-only) → battery optimization → media projection consent (at the moment of share, never earlier) → LIVE.
- LIVE: self preview, sharing indicator (always), assist truth + off-banner, prominent Stop, End session.
- Every outcome has a destination: deny → Home with honest feedback; permission denied → view-only or end; projection revoked by OS → share card back to consent; expiry mid-live (B4 fix: watchdog stops capture) → summary.

```mermaid
flowchart TD
  P[FCM push or Home hero] --> Q[Flow window 1: consent facts]
  Q -- Allow --> R[Notif perm if missing] --> S[Assist optional] --> T[Battery] --> U[Projection consent] --> V[LIVE]
  Q -- Deny --> Z1[Home + honest feedback]
  S -- skip --> V2[LIVE view-only]
  V -- recipient ends/stop --> Z[Summary → Home]
  V -- helper ends / timeout / revoke --> Z
```

## 5. Location-sharing journey (owner/elder side)

```
TRACKING → MY_SHARING → SELECT_SHARING_SCOPE → EXPLANATION → REQUIRED_PERMISSION (FINE, now) → AUTHORIZATION → START_SHARING → ACTIVE_STATUS → STOP/EXPIRE
```

- TRACKING → "My sharing" card → SELECT_SHARING_SCOPE (ONCE / TEMPORARY / UNTIL_STOP / WITH_HISTORY): each scope states in plain Bangla who sees what, for how long, whether history is saved.
- EXPLANATION then Android FINE permission (only here), then the authorization write (owner→recipient authz doc) → START (FGS) → ACTIVE status chip.
- Stop paths: prominent Stop, TEMPORARY expiry alarm, ONCE first-write auto-stop, sign-out teardown, relationship revoked (counterpart cannot revoke the authz — owner-only — but the pairing gate dies with the link).
- **Screen-share consent and location consent are never combined** — separate docs, separate flows, separate screens (as-is doctrine, restated).

## 6. View family location journey (supporter side)

```
FAMILY → SELECT_MEMBER → MEMBER_DETAIL → VIEW_LOCATION → LOCATION_MAP → LOCATION_DETAILS → HISTORY (if WITH_HISTORY)
```

- Map is the real osmdroid experience (v0.60+): member chips, freshness LIVE/STALE/OFFLINE, accuracy + updated time; details → open in external maps via `geo:`; HISTORY only when the owner granted WITH_HISTORY (retention policy surfaced; otherwise the entry point is not shown — honest absence, not a dead link).
- Unauthorized members simply do not appear as chips (read gate = rules), never "loading forever".

## 7. Places and alerts journey

```
TRACKING → MY_PLACES → ADD_PLACE → SET_NAME → SELECT_LOCATION (map pin at current fix) → SET_RADIUS (50..1000) → SELECT_ALERT_TYPE (arrive/depart) → SAVE → PLACE_ACTIVE
```

- PLACE_ACTIVE rows show radius/cooldown badges; TRIGGERED notifications deep-link to `tracking/places` (tested map) with the place highlighted; cooldown suppresses duplicates.
- Cap 20 places enforced with a visible limit note (as-is).

## 8. End-of-session journey

```
LIVE_SUPPORT → END_SESSION (confirm) → SESSION_TERMINATED (cleanup) → SESSION_SUMMARY → HOME
```

- Either side ends (confirmation dialog): status → ENDED+endedBy → **service watchdog stops capture immediately (target)** → signal teardown (`bye`, queue wipes) → SUMMARY (kind, duration, ended-by classification via `classifyEndedBy`) → HOME.
- Timeout/backend expiry: same path with endedBy='timeout' and honest labels; helper side auto-stops on status flip (as-is, kept).
- Sign-out (separate journey): full teardown (stop sharing + authz revoke, services stopped, presence+tokens deleted, local logs cleared — plus target: LocationHistoryLog + nicknames cleared (B12), then AuthGate).
- Account deletion (target): Settings → Account → typed confirmation → grace marker → Worker cascade after 24 h → sign-out state. Counterparts see the relationship end honestly (REVOKED label).

## 9. Journey ↔ notification destinations (matrix, tested + additions)

| Event | Tap destination | Fallback |
|---|---|---|
| session_asked | `home/session-flow/{id}` | Home |
| session_answered | `home/sessions/{id}` | Home |
| place arrival/departure | `tracking/places` | Home |
| pairing claimed (local) | `family/{relId}` | Family |
| guest expiry | `family` (row dimmed) | Family |
| sharing started/stopped (local) | `tracking` | Home |
| unknown (19-type matrix) | — | Home (`isResolvable` guard) |

## 10. Devil's advocate
- *"Onboarding adds steps for the elder."* Three taps, once, with an explicit skip for users who arrive by word of mouth; the alternative (empty Home, F1) is worse for the stated mission.
- *"Journeys 3/4 duplicate each other."* They are two sides of the SAME machine (§3 of WORKFLOW_STATE_MACHINES) — documented separately because the two roles experience different screens, which is exactly the point of the consent doctrine.

## 11. Remaining flow diagrams (Part-13 blueprint set — normal / failure / cancellation paths)

```mermaid
flowchart TD
  O1[App open] --> O2{onboarding flag?}
  O2 -- returning --> H[Home]
  O2 -- first --> W[Welcome slides] --> R[Role emphasis] --> A[Sign in / create]
  A -- error --> A
  A -- ok --> E[Home empty state]
  E -->|Connect family| P[Guided pairing] --> H2[Home with member]
  A -- interrupted, returns --> A
```

```mermaid
flowchart TD
  A1[Ask for help] --> A2[Review request] --> A3[Request sent 4 min deadline]
  A3 -->|recipient allows| A4[Recipient permission flow] --> A5[WebRTC connect]
  A5 -- ok --> A6[LIVE support] --> Z[Summary → Home]
  A3 -- denied --> Z2[Denied terminal → Home]
  A3 -- helper cancels --> Z3[Cancelled → Home]
  A3 -- deadline passes / offline recipient --> Z4[Expired → re-ask surface]
  A5 -- connection fails --> A7[Diag sheet + view-only retry]
  A6 -- revoked / timeout / either ends --> Z
```

```mermaid
flowchart TD
  L1[My sharing card] --> L2[Scope picker ONCE/TEMP/UNTIL_STOP/WITH_HISTORY]
  L2 --> L3[Explanation + who sees what] --> L4[Android FINE permission NOW]
  L4 -- denied --> L2
  L4 -- granted --> L5[Authz written] --> L6[FGS starts, fixes written]
  L6 -->|stop tapped| L9[Stop: doc delete + revoke] --> OFF[OFF]
  L6 -->|ONCE first write / TEMP alarm| L9
  L6 -->|sign-out / app killed| L8[No zombie: START_NOT_STICKY; authz state decides next start] --> OFF
  L6 -->|counterpart link revoked| L10[Pairing gate dies, sharing keeps for other authorized members] --> OFF
  L6 -->|WITH_HISTORY| L11[History written per retention] -->|expiry| L12[Invisible → purged]
```

```mermaid
flowchart TD
  H1[Member detail → Journey history] --> H2{WITH_HISTORY granted?}
  H2 -- no --> H0[Entry point hidden — honest absence]
  H2 -- yes --> H3[Day chips 7 days] --> H4[Bounded one-shot read]
  H4 --> H5[Journey summary MovementClassifier]
  H5 -->|owner| H6[Delete record / day — confirm]
  H4 -- no data --> H7[Empty day, honest]
```

```mermaid
flowchart TD
  S1[Settings → Sign out] --> S2[Stop sharing: live doc delete + authz revoke]
  S2 --> S3[Stop screen-share service + watchdog] --> S4[Delete presence + fcmTokens]
  S4 --> S5[Clear local: notifications log, places cache, history log, nicknames, deep links]
  S5 --> S6[FirebaseAuth.signOut] --> S7[AuthGate]
  D1[Settings → Delete account] --> D2[Typed confirmation] --> D3[deletionRequestedAt marker, 24 h grace]
  D3 -- user returns, abort --> D9[Marker removed, nothing happened]
  D3 -- grace passes --> D4[Worker cascade: sessions ENDED, rels REVOKED, own docs deleted]
  D4 --> D5[Manifest verified] --> D6[AuthGate; counterpart sees honest REVOKED state]
```
