# MIGRATION AND COMPATIBILITY PLAN — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** Existing users and data are assumed (never a blank database). No change below deletes user-visible data; every change is additive except one field (`pairingInvitations.token`), which has TTL-based natural expiry and a two-window cutover.

## 1. Old → new schema summary (full per-collection specs in `NEW_DATABASE_SCHEMA.md`)

| Collection | Old (verified) | New (target) | Data migration needed |
|---|---|---|---|
| `pairingInvitations` | stores RAW `token`; any signed-in read; client-tx claim | `tokenHash` only; inviter-only read; Worker `/claim` | **None** — invitations TTL ≤10 min; old docs die naturally; two-window rules cutover (§3) |
| `supportSessions` | Worker writes `killPush*` fields on the main doc | same client schema; bookkeeping in `supportSessions/{id}/delivery` | None — additive subcollection; old `killPush*` fields simply stop being written (harmless residue on history docs) |
| `trustedDeviceRelationships` | client-lazy guest EXPIRED | + Worker sweep flips | None — additive |
| `users/{uid}` | profile fields | + `deletionRequestedAt?` (worker-only marker) | None — additive |
| `users/{uid}/locationHistory` | retention-invisible after expiry | + Worker `/purge` physically deletes | None — only already-invisible docs are deleted |
| `users/{uid}/devices` | vestigial (no writer since long ago) | rules entry retired in a later hardening pass | None — docs left unread |
| routes / deep links | 18 routes (tested matrix) | + `onboarding/welcome`, `onboarding/role` only | None — no renames; old local notif-log deep links keep resolving |
| tokens/theme | Clear Skies | Morning Light (B+) token swap | None — client-side constants only |

## 2. Rules deployment discipline (unchanged repo process)
1. Edit `firestore.rules` in a feature branch.
2. Deploy from console; then `scripts/verify-released-rules.mjs` must report **byte-exact** vs the repo (existing practice, worklog §102).
3. Run the full probe suites: `scripts/rules-negative-probe.mjs`, `rules-pairing-probe.mjs`, `rules-location-v2-probe.mjs`, `rules-liveLocations-probe.mjs`, `rules-placeAlerts-probe.mjs` + new probes for each new rule delta (claim windows, delivery subcollection, signal delete tightening, deletion marker).
4. Any negative probe regression = fail of the phase gate.

## 3. The one breaking change: pairing claim cutover (two windows)

**Window 1 (both paths alive):** deploy rules that accept BOTH the old raw-`token` field on create AND the new hash-only create; Worker `/claim` goes live; app vN+1 ships using `/claim`. Old installed clients (≤ vN) keep using the client transaction; their invitations still carry the raw token and still claim fine (rules still have the branch).
**Window 2 (old invitations guaranteed dead):** after ≥30 days OR when crash-free version adoption of vN+1 ≥ threshold, deploy rules that (a) forbid the raw `token` field on create, (b) remove the client claim branch, (c) restrict `get` to the inviter. Any unclaimed invitation from before is long-expired (10-min TTL) — nothing to migrate.
**Rollback per window:** re-deploy the previous rules file + previous APK (both are tagged artifacts); no data was touched, so rollback is byte-clean.

Compatibility constraint: the two windows never require the same user to update; a mixed-version family (grandparent on vN, child on vN+1) can still pair in Window 1 (either side's create path works; claims: vN uses client-tx, vN+1 uses Worker — both valid in W1 rules).

## 4. Worker deployment
- Endpoints are added to the existing `cloudflare/killpush-worker.js` deployment; secrets unchanged.
- `/sweep` + `/purge` cron activation = edit `wrangler.toml` `crons` + deploy. Rollback: set `crons = []` again (behavior returns to today's lazy model — access gates were always server-checked on read, so no security delta either way; only label latency).
- `/deleteAccount` requires a deliberate owner action to fire (typed confirmation + 24 h marker grace); rollback pre-cascade = remove marker.

## 5. Client releases & version compatibility
- v2 client floor: `minSdk 26 / target 34` unchanged; no new Android permissions (matrix unchanged) → store update is routine.
- Each phase ships app + (when needed) rules + worker in ONE coordinated train: app first (tolerates old rules — all new client features are additive reads), rules second (tolerate old app), worker last (idempotent endpoints tolerate old app push payloads). The claim path is the ONLY ordering-sensitive train → the two-window plan.
- Firestore listeners and doc shapes: new clients read new subcollections but old servers/old docs simply yield empty (additive default = "no push bookkeeping yet") — no client crash paths.

## 6. Deletion cascade semantics (privacy boundary)
Account deletion removes the user's OWN docs; counterpart-visible shared facts (their copy of the relationship, their session history rows) are handled as: own-side relationship docs carry the pair — the relationship is a SINGLE doc shared by the pair (id = pairKey). The Worker therefore, on `/deleteAccount`: ENDEDs open sessions (endedBy=uid), sets the relationship REVOKED (a terminal, honest state the counterpart sees — NOT a silent disappearance), then deletes the departing user's own docs (profile, devices, presence, tokens, live location, history, places). The counterpart keeps their side's session history labels with the counterpart shown as "(removed user)". This preserves "never hide sharing facts" while removing the deleted user's data.

## 7. Disposition of in-flight work (repo state, verified)
- `feature/usability-completion-wave` @ `a6a54cf` (v0.65.0/86, 13 commits, complete with change report) is **local-only; not pushed** (push credentials expired in this sandbox). REQUIRED: obtain a fresh PAT (the old one must be treated as exposed — revoke it in GitHub settings) → push the branch → merge as the baseline BEFORE v2 Phase 1 begins, so v2 work does not fork from an unmerged tree. All v2 phases are planned ON TOP of that baseline.
- The unpushed branch's visual layer (Clear Skies tokens) is superseded by Morning Light in Phase 4 — but every functional fix in the wave (real map, places/history screens, l10n parity, reliability caps) is retained as the substrate.

## 8. Data-loss prevention checklist (per phase)
No phase deletes user-visible docs. The only deletions anywhere in v2: (a) already-invisible expired history (purge), (b) guest relationship docs removed exactly as today (user-initiated), (c) account deletion (user-initiated, 24 h grace, typed confirm). Rollback artifacts: every rules file and APK build retained; Worker versions tagged; worklog entries per phase (repo discipline).

## 9. Devil's advocate
- *"Window 1 keeps the raw-token create branch for 30 days — the B1 exposure persists."* Correct — with two mitigations during the window: the QR still requires the code, and the exposure requires an in-project authenticated attacker (small trust boundary). The alternative (instant flip) breaks mixed-version families mid-pairing, violating the compatibility rule. Documented cost, bounded time.
- *"Do we even need the hash field if reads become inviter-only?"* Defense in depth: rules drift is the app's own history (worklog §102 caught byte-drift); the hash makes a rules regression non-catastrophic. Cost: 64 bytes/invite that dies in 10 minutes.
