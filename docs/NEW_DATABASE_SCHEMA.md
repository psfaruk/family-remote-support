# NEW DATABASE SCHEMA — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** Current schema verified in `CURRENT_STATE_AUDIT.md` §3; only deltas from the audited v0.65 schema are design changes.
> Principle: **no collection is renamed, no document is deleted for convenience, and every change is additive** except the single `pairingInvitations.token` field, which has a two-window cutover plan (`MIGRATION_AND_COMPATIBILITY_PLAN.md` §3).

## 1. Entity relationship overview

```mermaid
erDiagram
  USERS ||--o{ DEVICES : "owns (retire ADR-11)"
  USERS ||--o{ FCM_TOKENS : "registers"
  USERS ||--o{ DEVICE_PRESENCE : "heartbeats"
  USERS ||--o{ LOCATION_HISTORY : "owns trail"
  USERS ||--o{ PLACE_ALERTS : "defines"
  USERS ||--o{ LOCATION_AUTHORIZATIONS : "grants (owner)"
  USERS ||--o{ PAIRING_INVITATIONS : "creates"
  PAIRING_INVITATIONS ||--|| TRUSTED_DEVICE_RELATIONSHIPS : "claim produces"
  TRUSTED_DEVICE_RELATIONSHIPS ||--o{ SUPPORT_SESSIONS : "rides on"
  SUPPORT_SESSIONS ||--o{ SIGNAL : "webrtc signaling"
  SUPPORT_SESSIONS ||--o{ DELIVERY : "worker push log (NEW)"
  TRUSTED_DEVICE_RELATIONSHIPS ||--o{ LOCATION_AUTHORIZATIONS : "family-or-paired gate"
  LIVE_LOCATIONS }o--|| USERS : "owner fixes"
  LIVE_LOCATIONS }o--|| LOCATION_AUTHORIZATIONS : "read gate"
```

## 2. Collection specifications

Legend for each: **ID** (document ID strategy) · **R/W** (authorized readers / writers — what rules enforce) · **Retention** · **Delete** · **Idx** (indexes) · **Mode** (realtime listener vs one-shot read).

### 2.1 `users/{uid}`
Fields: `displayName str≤300, email str≤320, photoUrl str≤2048, createdAt, updatedAt` (+ target `deletionRequestedAt ts?` — worker-only marker, grace window).
ID: Firebase Auth uid. R/W: self only. Retention: account lifetime. Delete: **false by rules; only Worker `/deleteAccount` cascade**. Idx: none. Mode: read on profile UI (rare).

### 2.2 `users/{uid}/devices/{deviceId}` — RETIRE (ADR-11)
No writer exists since device metadata moved to invitations/presence (audit B8). Retention: existing docs left unread (zero risk), rules entry removed in a later hardening pass. No migration.

### 2.3 `pairingInvitations/{invId}`  **CHANGED (B1 fix)**
Current: stores RAW `token`; readable by any signed-in user.
Target fields: `inviterUid, inviterEmail, recipientEmail, kind 'family'|'guest', tokenHash str64 (SHA-256), status PENDING|PAIRED|CANCELLED, claimedBy?, claimedEmail?, claimedAt?, expiresAt (≤ now+10m), createdAt, updatedAt`.
ID: 12 chars from a 31-glyph alphabet (kept; the ID is no longer the only secret once reads are restricted).
R/W: **read: inviter only** (rules change); create: inviter; update: PENDING→PAIRED **by Worker only** (admin SDK; rules stop offering the claim branch after cutover window 2), PENDING→CANCELLED by inviter; delete: inviter.
Retention: 10-minute TTL then natural dead doc; `claim` path is the only consumer. Mode: inviter-side realtime watch during the pairing flow only.

### 2.4 `trustedDeviceRelationships/{relId}`
Fields (unchanged): `helperUid, helperEmail, recipientUid, recipientEmail, recipientDeviceModel, kind 'family'|'guest', status ACTIVE|REVOKED|EXPIRED, pairKey 'helper_recipient', guestExpiresAt? (guest), createdAt, updatedAt, lastActivatedAt?`.
ID: `pairKey` composite. R/W: participants read; create via Worker `/claim`; update: participant REVOKED (either), guest EXPIRED **now also Worker `/sweep`**; delete: guest only, either participant. Retention: family = forever (audit trail); guest EXPIRED rows kept until removed. Mode: realtime, both role queries in the ONE HomeViewModel listener (quota).

### 2.5 `devicePresence/{docId}`
`uid, deviceId (uid_+24hex), model, lastSeenAt, updatedAt`. R/W: own write; paired devices read (window-checked for guests). Retention: rolling 20-minute semantic window (ONLINE). Delete: on sign-out (own). Mode: per-live-guest-relation listener only.

### 2.6 `fcmTokens/{tokenId}` — `uid, deviceId, token, updatedAt`; ID: SHA-256(token) first 24 hex; own-only; delete on sign-out. Mode: writes only.

### 2.7 `supportSessions/{sessionId}`
Client-writable fields (unchanged contract): `relId, helperUid, helperEmail, recipientUid, recipientEmail, recipientDeviceModel, status REQUESTED|ACTIVE|DENIED|CANCELLED|EXPIRED|ENDED, kind, requestedAt, respondDeadline, sessionEndsAt?, endedBy?, createdAt, updatedAt`.
Worker bookkeeping fields **move out** (B3): the existing `killPushClaimAt/killPushSentAt/killPushStatus` become **`supportSessions/{id}/delivery/{event}`** (NEW subcollection: `event, sentAt, status, tokenCount, error?`), readable by participants, client-write **false**.
R/W: participants; create helper only; status transitions per §WORKFLOW_STATE_MACHINES; delete **false** (audit trail + summary screens rely on history). Mode: realtime, open sessions only (limit 10).

### 2.8 `supportSessions/{sessionId}/signal/{sigId}`
`aud, from, type offer|answer|ice|watch|bye|cmd|cmdack, payload, ep, createdAt`. R/W: aud-read, participant-write with `from==me, aud==other`, session ACTIVE & unexpired. **Target rule tightening (B7): delete only own-audience docs.** Retention: cleared at teardown (best-effort). Mode: aud-filtered listener.

### 2.9 `config/{docId}` — `turn`, `quality`, `notify {url}`. Any signed-in read (accepted exposure — ADR-09); write: console only (never by any client or the Worker at runtime). Mode: one-shot with cache (10 min / 60 s).

### 2.10 `liveLocations/{docId}`
`uid, deviceId, lat ±90, lng ±180, accuracy 0..100000, updatedAt, appVersionCode, speed?, sharingEnabled=true`. ID `uid_+24hex` (one doc per device). R/W: owner write; read: owner, or `pairingActiveWith && sharingEnabled`, or `locationAuthzFeature('liveEnabled') && familyOrPaired`. Retention: deleted at stop. Mode: single-doc listener while the tracking screen is open.

### 2.11 `locationAuthorizations/{authzId}`
`recipientUid, ownerUid, deviceId (ID=recipient_owner_deviceId), recipientKind family|guest, scope ONCE|TEMPORARY|UNTIL_STOP|WITH_HISTORY, expiresAt? (iff ONCE/TEMP), liveEnabled, historyEnabled, retentionPolicy NONE|H24|D7|D30 (≠NONE ⇒ WITH_HISTORY+historyEnabled), createdAt, updatedAt, revokedAt? (terminal)`.
R/W: owner+recipient read; owner write; revoke terminal (re-grant = delete+recreate); delete owner. Retention: until revoke (history retention enforced on history docs, not here). Mode: recipient-side one-shot read + owner-side UI state.

### 2.12 `users/{ownerUid}/locationHistory/{recordId}`
`fix fields + provider fused|gps|network|platform, recordedAt, receivedAt, retentionExpiresAt` (ID: `{24hex}_{millis}`). R/W: owner only, and only while `retentionExpiresAt > now` (±5 min skew on list). Retention: policy-driven; **target: Worker `/purge` cron makes physical deletion real (B6)**. Mode: day-bounded one-shot reads.

### 2.13 `placeAlerts/{docId}`
`uid, name ≤64, lat, lng, radius 50..1000 m, arrival bool, departure bool, cooldown 5..120 min, createdAt, updatedAt, appVersionCode` (ID `uid_+16hex`, cap 20). R/W: owner-only. Retention: until deleted. Mode: owner one-shot list + in-FGS local registry.

### 2.14 `activityEvents` — **DEFERRED (ADR-12)**, not created in this architecture. Local NotificationsLog remains the activity feed.

## 3. Access matrix summary (who can read/write what — enforced by rules)

| Collection | Owner | Other participant | Guest (live window) | Worker (admin) | Anyone signed-in |
|---|---|---|---|---|---|
| users | RW | — | — | cascade only | — |
| pairingInvitations | RW | — (target) | — | claim | ❌ (target: no read) |
| relationships | RW participants | R | R (window) | expire | — |
| supportSessions | RW participants | R | R | sweep/END | — |
| signal | R(aud)/W | R(aud)/W | same | — | — |
| liveLocations | RW | R via gate | R via gate | — | — |
| locationAuthorizations | RW | R | R | — | — |
| locationHistory | RW (owner only) | R via authz feature | R via pairing | purge | — |
| placeAlerts | RW | — | — | — | — |
| devicePresence / fcmTokens | RW own | R via pairing (presence) | R window | — | — |
| config | R | R | R | — | R (accepted, ADR-09) |

## 4. Index plan (target)
- `supportSessions`: composite (status, requestedAt desc) for the watch query + (relId, status) for the one-open-session check — created via `scripts/create-location-index.mjs`-style Node script (repo pattern).
- `locationHistory`: (owner path, recordedAt range) — already required by day reads.
- `trustedDeviceRelationships`: (helperUid, status) + (recipientUid, status) — both role queries already exist; verify composite indexes exist in the target project (audit found none documented; creating them is a Phase 2 checklist item, not a schema change).
- Nothing else needs indexes (all other reads are point reads or participant-scoped small lists).

## 5. Devil's advocate
- *"`delivery` subcollection is another collection to keep consistent."* It replaces three undocumented fields on the main doc (B3) — strict win for schema honesty; the notification center can surface delivery failures per session without reading the main doc's worker-only fields.
- *"Why keep EXPIRED/REVOKED relationships forever?"* They are the family's audit trail ("Grandpa's helper was revoked on …"). Firestore cost: a few hundred bytes per link. Quota impact negligible.
- *"History purge deletes data — the prompt forbids data loss."* Purge deletes only docs whose `retentionExpiresAt` has ALREADY made them invisible to every reader (rules L823–832). No accessible data is ever deleted; the owner's chosen retention policy is the authority.
