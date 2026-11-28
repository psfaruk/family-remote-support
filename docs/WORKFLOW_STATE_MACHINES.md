# WORKFLOW STATE MACHINES — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** Machines marked **[as-is]** document verified v0.65 behavior (rules + repos); machines with **[target]** rows include the v2 deltas. Constants table at §8 is the single source for every timeout in the system.

## 1. Pairing state machine

```mermaid
stateDiagram-v2
  [*] --> IDLE
  IDLE --> PENDING: inviter creates code (5 min TTL)
  PENDING --> PAIRED: Worker /claim validates token hash (target; as-is: client tx)
  PENDING --> CANCELLED: inviter cancels
  PENDING --> EXPIRED: TTL passes (lazy / sweep)
  PAIRED --> [*]: relationship created (ACTIVE)
  CANCELLED --> [*]
  EXPIRED --> [*]
```

| Transition | Actor | Preconditions | Validation | DB write | Next state | Notification | Failure → |
|---|---|---|---|---|---|---|---|
| IDLE→PENDING | inviter | signed-in | rules: inviter-only create, TTL ≤10 min, hash 64 hex | invitation create | WAITING_SCAN | — | create error → stay IDLE |
| PENDING→PAIRED | joiner | code+token known, invite live | **target: Worker** — hash match, rate ≤5/invite & ≤20/uid/h, TTL, claimedBy empty | tx: invitation→PAIRED + relationship ACTIVE | PAIRED | none (both sides live) | 410/409/429 (error codes: `NEW_BACKEND_ARCHITECTURE.md` §6) |
| PENDING→CANCELLED | inviter | PENDING | diff-fenced update | invitation update | CANCELLED | — | error surfaced |
| PENDING→EXPIRED | time | TTL passed | lazy read OR sweep | status update | EXPIRED (derived) | — | — |

## 2. Relationship state machine (family & guest)

```mermaid
stateDiagram-v2
  [*] --> ACTIVE: pairing claim (fresh invite, same kind)
  ACTIVE --> REVOKED: either participant (terminal)
  ACTIVE --> EXPIRED: guest window passes (target: Worker sweep / as-is: lazy)
  ACTIVE --> ACTIVE: re-activation family↔family via fresh PAIRED invite (target rules unchanged)
  REVOKED --> [*]
  EXPIRED --> DELETED: guest removed by either participant
```

| Transition | Actor | Preconditions | Validation | Next state | Notification | Failure → |
|---|---|---|---|---|---|---|
| →ACTIVE | joiner (via claim) | invitation PAIRED; kind matches; guest: window ≤3 h server-bound | rules create fence (as-is) / Worker tx (target) | ACTIVE | both sides: relationship listener | 409 if re-activation rules violated |
| ACTIVE→REVOKED | either | ACTIVE | rules: diff {status,updatedAt}; kills pair's open sessions first | REVOKED (terminal) | session END visible to other side | error surfaced |
| ACTIVE→EXPIRED | time | guest, `guestExpiresAt` passed | every read gate already denies; **target: Worker `/sweep` flips label ≤15 min** | EXPIRED (terminal) | Family list row dims | — |
| EXPIRED→deleted | either participant | guest doc only | rules delete fence | gone | — | — |

**Doctrine (unchanged, restated):** re-pairing after REVOKED creates a NEW relationship via a fresh PAIRED invite of the same kind (anti "revoked access silently returns"); pairing never implies screen or location permission.

## 3. Support session state machine (consent lifecycle)

```mermaid
stateDiagram-v2
  [*] --> REQUESTED: helper asks (4 min respond deadline)
  REQUESTED --> ACTIVE: recipient allows (consent, 15 min sessionEndsAt, guest ≤ window)
  REQUESTED --> DENIED: recipient denies
  REQUESTED --> CANCELLED: helper cancels
  REQUESTED --> EXPIRED: deadline passes (lazy + sweep)
  ACTIVE --> ENDED: either ends (endedBy) / timeout sweep
  ACTIVE --> EXPIRED: sessionEndsAt passes (lazy + sweep)
  DENIED --> [*]
  CANCELLED --> [*]
  EXPIRED --> [*]
  ENDED --> [*]
```

| Transition | Actor | Preconditions | Validation (authority) | DB write | Notification | Failure → |
|---|---|---|---|---|---|---|
| →REQUESTED | helper (guest: helper-direction only) | rel ACTIVE; guest window live; no open session for pair (client check + rules fences) | rules: direction, rel ACTIVE, deadline ∈ (0,5 m], field caps | create | Worker `/notify` → FCM to recipient (idempotent) | zombie cleanup ≤4 rounds |
| REQUESTED→ACTIVE | **recipient only** | within respondDeadline | rules: recipient, sessionEndsAt ∈ (now, now+20 m], guest cap = rel window | status+sessionEndsAt update | `/notify` "answered" to helper | deadline passed → EXPIRED |
| REQUESTED→DENIED | recipient | REQUESTED | rules | status update | answered push | — |
| REQUESTED→CANCELLED | helper | REQUESTED | rules | status update | answered push | — |
| REQUESTED/ACTIVE→EXPIRED | time | deadlines passed | lazy staleness (ServerClock) + **target: Worker `/sweep` every 15 min** | status update | — | — |
| ACTIVE→ENDED | either (endedBy=uid or 'timeout') | ACTIVE | rules | status+endedBy update | — | — |

**v2 additions (engineering, not state changes):** (a) `SessionWatchdog` in `ScreenShareService` observes the session doc and stops capture when status ≠ ACTIVE — closes B4 without touching the WebRTC engine; (b) worker bookkeeping leaves the main doc (`delivery` subcollection) — closes B3.

**Consent facts that must be on screen at REQUESTED→ACTIVE (journey §5.4):** who is asking (nickname+device), what access is requested (screen + optional touch), how long (≤15 min), how to stop (one visible End).

## 4. Location sharing state machine

```mermaid
stateDiagram-v2
  [*] --> OFF
  OFF --> AUTHORIZED: owner picks scope + grants (authz doc)
  AUTHORIZED --> SHARING: FGS starts writing fixes (owner device)
  SHARING --> STOPPING: stop tapped / scope expires / sign-out / revoke
  STOPPING --> OFF: live doc deleted + authz revoked (UNTIL_STOP) or expired (ONCE/TEMP)
  OFF --> OFF: history retained per policy (WITH_HISTORY)
```

Scope policies (four, from `locationAuthorizations.scope`):
- **ONCE** — grant expires 15 min after activation; auto-stop after first accepted write.
- **TEMPORARY** — grant carries `expiresAt`; FGS backstop + alarm stop.
- **UNTIL_STOP** — no expiry; every stop path revokes (terminal `revokedAt`).
- **WITH_HISTORY** — UNTIL_STOP semantics + history written with `retentionExpiresAt` per policy (H24/D7/D30).

| Transition | Actor | Preconditions | Authority | DB write | Failure → |
|---|---|---|---|---|---|
| OFF→AUTHORIZED | owner | recipient chosen (family/guest), scope valid | rules: owner-only create; scope/expires coupling | authz create | offline flush queue retries |
| AUTHORIZED→SHARING | owner device | Android FINE permission granted at this moment (never earlier) | service gates: accuracy ≤100 m, movement ≥25 m, cadence 30 s/1 m/5 m | liveLocations fix writes (+ history) | FGS START_NOT_STICKY — no zombie restarts |
| SHARING→STOPPING | owner (stop), time (ONCE/TEMP expiry), auth event (sign-out), counterpart (revoke is owner-only — so: relationship revoked by other side ends pairing gate) | any | all stop paths delete live doc + revoke authz | docs deleted/updated | offline stop flushes on next start |
| expiry (WITH_HISTORY) | time | retentionExpiresAt passed | rules make reads invisible; **target: Worker `/purge` physically deletes ≤200/pass** | docs deleted | leak bounded |

**Freshness (derived, never stored as fact):** LIVE ≤90 s, STALE ≤10 min, OFFLINE older — `LocFreshness` (as-is, unchanged). An old coordinate is NEVER labeled LIVE.

## 5. Place alert state machine

```mermaid
stateDiagram-v2
  [*] --> DRAFT: owner adds place (name, radius 50..1000 m, arrival/departure)
  DRAFT --> ACTIVE: saved (cap 20)
  ACTIVE --> TRIGGERED: enter ≤ radius / exit ≥ radius+25 m (hysteresis)
  TRIGGERED --> COOLDOWN: alert emitted (cooldown 5..120 min per place)
  COOLDOWN --> ACTIVE: cooldown elapses (duplicate-event protection)
  ACTIVE --> DELETED: owner deletes
```

As-is engine verified (20 tests: silent first sighting, hysteresis, cooldown gates emission only, delete/re-add pruning). v2 change: UI completion only (screens exist since v0.61); engine constants are locked decisions D1–D13 — untouched. Notification → deep link → `tracking/places` (tested).

## 6. Notification lifecycle

```mermaid
stateDiagram-v2
  [*] --> CREATED: business event (rules-fenced write)
  CREATED --> SENT: Worker /notify → FCM (delivery subcollection log)
  SENT --> OPENED: tray tap → deep link (DeepLinks bus, consume-once)
  OPENED --> ACTION_COMPLETED: screen offers the exact next step
  SENT --> FAILED: FCM error → WorkManager retry ≤3 (never mutates the business state)
  CREATED --> SKIPPED: app in foreground → in-app banner/local log only
```

**Doctrine (as-is, restated as law):** notifications are *messages about state*, never the authority that creates it. Delivery failure never rolls back the session/ask itself. Tap = navigation, **never consent** (Allow/Deny from the shade still pass through the same rules-checked repo calls — `SessionActionReceiver`).

## 7. Transition contracts (the sensitive set)

Format per Master Prompt §4.5; full table only for operations whose validation moves or hardens in v2 (the rest are unchanged rules-fenced client writes — see `FRONTEND_BACKEND_MAPPING.md`):

**T1 — Pairing claim** → see `NEW_BACKEND_ARCHITECTURE.md` §5 (full contract).
**T2 — Relationship expire (guest)**: Actor: time; Precondition: `guestExpiresAt < now`; Validation: Worker SA read; Write: status→EXPIRED; Event: relationship listeners fire; Notification: none (access already dead at every gate); Failure: none (idempotent); Retry: safe; Terminal: yes.
**T3 — Session sweep**: Actor: Worker cron (15 min); Precondition: REQUESTED past deadline+grace, or ACTIVE past sessionEndsAt+25 min; Validation: SA query status==open; Write: →EXPIRED / →ENDED(endedBy='timeout', cap 50/pass); Event: listeners; Notification: none (deadline states are visible); Failure: re-runnable; Terminal: yes.
**T4 — History purge**: Actor: Worker cron (6 h); Precondition: `retentionExpiresAt < now-5m`; Write: delete ≤200; Failure: re-runnable; Terminal: yes. No readable data is ever deleted.
**T5 — Account deletion**: Actor: user (typed confirmation) → Worker after 24 h grace (`users/{uid}.deletionRequestedAt` marker); Validation: ID token + marker age; Write: cascade own docs (users, devices, presence, fcmTokens, liveLocations, history, placeAlerts; own-side relationships → REVOKED; open sessions → ENDED(endedBy=uid)); Event: counterpart listeners; Notification: none; Failure: staged/resumable manifest; Terminal: yes (irreversible after grace).
**T6 — Session watchdog stop**: Actor: `SessionWatchdog` (service tier); Precondition: session status ≠ ACTIVE OR sessionEndsAt passed; Validation: listener on session doc; Action: stop capture + teardown; Failure: FGS lifecycle guarantees stop; Retry: safe.

## 8. Constants table (single source of truth)

| Constant | Value (client / server ceiling) | Where enforced |
|---|---|---|
| Invitation TTL | 5 min (client) / 10 min (rules ceiling) | PairingRepo L168 / rules |
| Guest window | 2 h (client claim) / 3 h (rules ceiling) | PairingRepo L176 / rules |
| Ask respond deadline | 4 min / 5 min | SessionRepo L86 / rules |
| Session lifetime | 15 min / 20 min | SessionRepo L88 / rules |
| Presence ONLINE/STALE | 20 min / 60 min | PresenceRepo |
| Location fix cadence | 30 s / 1 m / 5 m (+stationary ×2 backoff) | LocationShareService |
| LIVE / STALE freshness | 90 s / 10 min | LocFreshness |
| Signal cmd freshness / rate / epoch | ≤15 s server createdAt / ≤25/s / epoch match | engine L1414–1429 |
| Sweep / purge cadence (target) | 15 min / 6 h | wrangler.toml crons |
| Claim rate limits (target) | 5/invite, 20/uid/hour | Worker /claim |

## 9. Devil's advocate
- *"Why keep client-side writes for grant/deny at all?"* Rules fence them completely (participant, deadline, bounds) and moving them to the Worker would add latency + a new failure mode to the elder's consent path. The audit found no gap in those fences. We only move what rules cannot express (B1 claim, B5/B6/B11 time flips, B13 cascade).
- *"Two machines (relationship EXPIRED + session EXPIRED) rely on lazy flips today."* Correct — and every read gate still denies on time (verified), so the risk is label lag, not access. The Worker sweep turns label lag into ≤15 min. That is the proportionate fix.
