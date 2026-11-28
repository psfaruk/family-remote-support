# NEW BACKEND ARCHITECTURE — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** Nothing in this document has been deployed.

## 1. Decision: target backend architecture (Options A / B / C)

Scored 1–5 (5 = best for this product; cost/complexity rows: 5 = cheap/simple).

| Criterion | A — Improved Firebase | B — Modular backend | C — Hybrid (Auth + Firestore + trusted Worker + FCM) |
|---|---|---|---|
| Security enforcement | 3 (rules can't rate-limit / do time-flips / hide tokens) | 5 | 5 (rules + Worker for what rules cannot express) |
| Development complexity | 5 | 1 (rewrite of 6 repos, auth, deployment) | 4 (one Worker already exists, extended) |
| Hosting cost / free tier | 5 | 1–2 (always-on service costs) | 5 (Cloudflare free 100k req/day ≫ expected volume) |
| Realtime performance | 5 | 2–3 (must rebuild listeners) | 5 (Firestore listeners unchanged) |
| Scalability (family scale) | 5 | 5 | 5 |
| Data consistency | 3 (client transactions only) | 5 | 5 (Worker SA transactions) |
| Operational maintenance | 5 (nothing to run) | 2 (deploy, monitor, restart) | 4 (one Worker, already deployed & proven) |
| Android integration | 5 | 3 | 5 (SDKs unchanged) |
| Migration difficulty | 5 (none) | 1 (full data migration) | 4 (additive; two 10-minute cutover windows) |
| Quota discipline preserved | 5 | 2 | 5 |

**Recommendation: Option C — "Firestore + rules + authoritative Transition Worker".**
B is rejected: it destroys the working rules/realtime/quota substrate to chase architectural fashion, exactly what the Master Prompt forbids ("Do not migrate working infrastructure merely to make the architecture look modern"). Pure A is rejected because the audit found concrete things rules *cannot* express (B1, B3–B6, B11, B13): rate-limited secret verification, server-initiated time flips, cross-tier idempotent push, deletion cascade. C keeps A's strengths and closes exactly those gaps with a Worker that already exists and already does this pattern for `/notify`.

**The Worker Doctrine (the core rule of Architecture v2):**
1. Clients keep writing state that rules can fully fence and validate (grant/deny/cancel/end a session, authz grant/revoke, place CRUD, presence, fixes) — the rules remain the final authority in those paths, as today.
2. The Worker owns **only what rules cannot express**: `claim` (pairing redemption), `expire` (guest relationships), `sweep` (zombie sessions — activate the existing endpoint), `purge` (expired location history), `deleteAccount` (cascade), `notify` (FCM, as today).
3. Everything the Worker writes is either admin-bypass (documented in the schema) or lands in worker-only subcollections (`supportSessions/{id}/delivery`) so the client-writable schema stays described 1:1 by the rules.
4. The Worker never grants anything by itself: every endpoint re-reads state and re-checks participant identity before acting.

## 2. Module map (20 modules)

| # | Module | Purpose (one line) | Data it owns | Key operations | Authorization |
|---|---|---|---|---|---|
| 1 | Identity & Auth | Who the user is | `users/{uid}` | sign-in/up/reset (client), ID-token verify (Worker) | self-write, rules-fenced |
| 2 | User Profile | Display name, photo | `users/{uid}` | update profile | self only |
| 3 | Device Management | This physical device identity | `users/{uid}/devices` (retire — ADR-11), `devicePresence`, `fcmTokens` | register heartbeat/token | own writes |
| 4 | Family Relationships | Permanent links | `trustedDeviceRelationships` | create (via claim), revoke, reactivate | participants; rules-fenced |
| 5 | Guest Access | Time-boxed links | same collection + `guestExpiresAt` | create with window, remove, **expire (Worker)** | participants; window re-checked at every gate |
| 6 | Pairing & Invitation | One-time codes | `pairingInvitations` | create (client), **claim (Worker)**, cancel, TTL | inviter create; hash-only storage |
| 7 | Permission & Authorization | Cross-feature gate model | — (concept; enforced per-collection) | — | the consent doctrine |
| 8 | Support Request | "Can you help me?" asks | `supportSessions` | request, deny, cancel | helper create / recipient deny / helper cancel; rules-fenced |
| 9 | Session Management | Consent lifecycle | `supportSessions` | grant (ACTIVE), end, expire (lazy + Worker sweep) | recipient grant; either end |
| 10 | WebRTC Signaling | offer/answer/ICE/watch/bye | `supportSessions/{id}/signal` | add, listen (aud), clear | participants, ACTIVE-only writes |
| 11 | Remote Control Authorization | Accessibility epoch gate | signal `cmd/cmdack` + engine epochs | execute cmds | epoch + freshness + rate caps (unchanged) |
| 12 | Live Location | Current fix sharing | `liveLocations` | write fixes, watch, delete | owner write; authz/pairing read gates |
| 13 | Location Authorization | Who may see what scope | `locationAuthorizations` | grant, revoke (terminal), re-grant | owner-only writes |
| 14 | Location History | Bounded retention trail | `users/{uid}/locationHistory` | write, day-read, delete, **purge (Worker)** | retention-gated reads |
| 15 | Saved Places | Geofence definitions | `placeAlerts` | CRUD | owner-only |
| 16 | Geofence Alerts | Arrival/departure engine | (client engine + `placeAlerts`) | enter/exit + cooldown | engine constants (D-locks) |
| 17 | Presence & Device Status | "Around recently?" telemetry | `devicePresence` | heartbeat, watch | own-write; paired-read |
| 18 | Notification Delivery | FCM + local center | `supportSessions/{id}/delivery` (NEW), local log | notify (Worker), mark-opened (local) | ID-token + participant check |
| 19 | Audit & Activity History | What happened feed | local `NotificationsLog` (server `activityEvents` = deferred ADR-12) | append local | own device |
| 20 | Account Deletion & Sign-out Cleanup | End of life | all own docs | sign-out teardown (client), **deleteAccount (Worker)** | ID-token + confirmation |

Modules do not secretly perform another module's job — e.g. Pairing (6) never touches sessions; Session (9) never reads locations; Deletion (20) is the only module allowed to cascade across modules.

## 3. Worker endpoints (target)

| Endpoint | Auth | Does | Writes | Idempotency |
|---|---|---|---|---|
| `POST /notify` (exists) | Firebase ID token | re-checks session state/participant, FCM ≤3 tokens | `supportSessions/{id}/delivery` (moved off the main doc — B3) | `updateTime` precondition (exists) |
| `POST /claim` (NEW) | ID token | verifies pairing code+token against stored **hash** (rate-limited: 5 attempts/invite, 20/uid/hour), then SA-transaction: invitation→PAIRED, relationship create/reactivate | invitation + relationship | transaction + `getAfter` semantics |
| `POST /sweep` (exists, **activate**) | `KILL_TOKEN` (shared bearer, keep) | zombie sessions →EXPIRED/ENDED(timeout, cap 50); guest rels → EXPIRED | sessions, relationships | re-runnable; cron `*/15` |
| `POST /purge` (NEW) | `KILL_TOKEN` | expired history docs delete (≤200/pass) | history | re-runnable; cron `0 */6` |
| `POST /deleteAccount` (NEW) | ID token + typed confirmation | cascade: own user doc, devices, presence, fcmTokens, own location docs/history/places, own-side sessions END, own-side relationships REVOKED; returns manifest | many (own-only) | staged + resumable |

All endpoints: same deployment (`cloudflare/`), secrets as today (`FIREBASE_SA_JSON`, `KILL_TOKEN`), no new infrastructure. Cron activation in `wrangler.toml` (`crons` array) — cost: free tier (10ms CPU / invocation, ~ hundreds/day worst case).

Devil's advocate on the Worker Doctrine: every new endpoint is a new attack surface; `/claim` rate limits must be per-uid AND per-invite; `/deleteAccount` is irreversible — it requires typed confirmation text and a 24 h grace "undo window" implemented as a staged marker (`users/{uid}.deletionRequestedAt`) with the Worker executing the cascade only after expiry. Counter-counter: this is still strictly safer than today, where none of these paths exist at all.

## 4. Module dependency & system diagrams

```mermaid
flowchart LR
  subgraph Android[Android app]
    UI[Compose UI + ViewModels]
    SVC[FGS: ScreenShare / LocationShare / Assist]
    LOC[Local: NotificationsLog, prefs]
  end
  subgraph Firebase
    AUTH[(Firebase Auth)]
    FS[(Firestore + rules)]
  end
  subgraph Cloudflare
    WK[Worker: claim/sweep/purge/deleteAccount/notify]
  end
  FCM[(FCM)]
  WEB[WebRTC peers + TURN]
  UI -->|rules-fenced writes| FS
  UI -->|listeners| FS
  UI -->|ID token| AUTH
  SVC -->|engine + fixes| FS
  UI -->|POST id-token| WK
  WK -->|admin SDK, bypass| FS
  WK -->|data push| FCM
  FCM -->|tray + deep link| UI
  SVC <-->|media| WEB
```

```mermaid
flowchart TD
  ID[1 Identity] --> RL[4/5 Family + Guest Relationships]
  PR[6 Pairing] -->|claim| RL
  RL --> SR[8 Support Request]
  SR --> SM[9 Session Mgmt]
  SM --> SG[10 Signaling] --> RC[11 Remote Control]
  SM --> ND[18 Notification Delivery]
  LA[13 Location Authz] --> LL[12 Live Location]
  LA --> LH[14 Location History]
  LL --> PA[15/16 Places + Alerts]
  LH -->|purge| WK[Worker]
  RL -->|expire| WK
  SM -->|sweep| WK
  PR -->|claim| WK
  WK2[20 Deletion] -.->|cascade| ID & RL & SM & LL & LH & PA
  PS[17 Presence] --> ND
```

## 5. Backend transition contracts (format)

Every sensitive operation gets a contract table (full set in `WORKFLOW_STATE_MACHINES.md` §7). Example — **Pairing claim (target)**:

| Field | Definition |
|---|---|
| Operation | `POST /claim {invitationId, code, token}` |
| Actor | The joining user (any signed-in account) |
| Current state | invitation PENDING, not expired |
| Preconditions | Relationship limit sane; kind family or guest window valid |
| Validation | token hash match; rate limits; invite TTL; claimedBy empty |
| Database write | invitation→PAIRED (+claimedAt); relationship create/reactivate (SA transaction) |
| Next state | relationship ACTIVE |
| Event | relationship listener fires on both phones |
| Notification | none (both sides are live in the flow) |
| Failure | 401 bad token (≤5 tries), 410 expired, 409 already-claimed, 429 rate-limited |
| Retry | Safe: entire call is one transaction; client retries with backoff |

## 6. Error codes (user-facing contract)

| Code | Source | User string (EN / BN) | UI behavior |
|---|---|---|---|
| `PERMISSION_DENIED` | rules | "You are not allowed to do that." / "এটা করার অনুমতি আপনার নেই।" | Stay + error panel |
| `UNAVAILABLE`/network | Firestore | "Check your internet connection." / "ইন্টারনেট সংযোগ দেখুন।" | Retry row |
| `410 EXPIRED` | Worker | "This code has expired. Ask for a new one." / "কোডটির সময় শেষ। নতুন কোড নিন।" | Back to create |
| `409 CLAIMED` | Worker | "This code was already used." / "কোডটি আগেই ব্যবহার হয়েছে।" | Back to create |
| `429 RATE` | Worker | "Too many tries. Wait a minute." / "অনেকবার চেষ্টা হয়েছে। একটু পরে করুন।" | Delay button |
| Session deadline pass | client/server | "The request timed out." / "অনুরোধের সময় শেষ হয়ে গেছে।" | Terminal state screen |

## 7. What we deliberately do NOT change

- Firestore rules remain the final authority for every client-writable path (the Worker only widens enforcement; never relaxes).
- The `/sweep` bearer-token model (dormant diagnostic → activated on a schedule; per-invite ID-token tier is `/notify` and `/claim`).
- No new collections except `supportSessions/{id}/delivery`; `activityEvents` deferred (ADR-12, quota).
- Firebase Auth, FCM data-only push, WebRTC engine, Accessibility service, geofence engine: untouched in this architecture (they are re-specified, not rebuilt).
