# CURRENT STATE AUDIT — Family Remote Support
**Stage:** Phase 0 of the Architecture Redefinition Master Prompt (planning only — no implementation yet).
**Auditor scope:** full repository, code-first; every claim below was verified against the working tree, not against older docs.
**Date of audit:** 2026-11-28.

---

## 1. Verified repository state

| Fact | Value (verified) |
|---|---|
| Repository | `github.com/psfaruk/family-remote-support` (local: `/home/z/my-project/family-remote-support`) |
| `main` HEAD | `d414c7f` — "Merge pull request #4 from psfaruk/feature/complete-ui-ux-redesign" (= `origin/main`; the Clear Skies redesign **is merged**) |
| Working tree / audited state | `feature/usability-completion-wave` @ `a6a54cf` — 13 commits **on top of main**, NOT pushed (no remote branch exists; `.secrets/` push credentials are absent from this sandbox, so a fresh PAT is required to push it; worklog §114 records "PR #5 open" but the remote shows no such branch → re-push needed) |
| App version | v0.65.0 / versionCode 86 (`app/build.gradle.kts` L334–335) |
| Stack | Kotlin, Jetpack Compose + Material 3 (BOM 2024.09.03), Navigation-Compose 2.8.2, Firebase BOM 33.4.0, WebRTC `stream-webrtc-android` 1.3.8, osmdroid 6.1.18, CameraX + ML Kit barcode, WorkManager, minSdk 26 / target 34, R8 release build |

The audit below describes the **wave HEAD (a6a54cf)**, which is a strict superset of `main` (redesign + usability phases 0–8: real osmdroid map, real Places/History screens, scope picker, notification/nav integrity, l10n parity, reliability caps, +5,749/−2,046 lines).

**Master-prompt assumption vs reality:** the prompt says "Current branch: main". The true latest state is `main` + the unpushed usability wave. This audit covers the latest state; the disposition of the unpushed branch is a decision item (see `ARCHITECTURE_DECISIONS.md` ADR-15 and `MIGRATION_AND_COMPATIBILITY_PLAN.md` §7).

## 2. System inventory (verified)

**Frontend:** single-activity shell (`MainActivity` → `RootShell`, `ui/nav/AppNav.kt`). 4 bottom tabs — Home / Family / Tracking / Settings — plus a bell-driven `notifications` route (tab-less). 18 routes total. Full-screen `AuthGate` while unauthenticated; immersive `home/session-flow/{id}` hides both bars. **No onboarding layer exists at all** — a brand-new user goes AuthGate → empty Home tab; default locale is Bangla (`LangPrefBus`, `ui/Lang.kt` L42); 15 locales at full 865-key parity (bn: 853 = 865 − 5 non-translatable − 12 bilingual-by-design keys).

**State layer:** two ViewModels — `HomeViewModel` (the ONE shared watcher: sessions, relationships, per-live-guest presence; quota discipline) and `AddViewModel` (pairing FSM: IDLE→CREATING→PENDING→PAIRED/CANCELLED, derived EXPIRED). `ScreenShareEngine` is a process-singleton state machine (WebRTC). Five singleton buses: Lang, Theme, EventBanner, DeepLinks, NotificationsLog.

**Backend (rules = final authority, 972 lines, negative-probe verified):** collections `users/{uid}` (+`devices/`), `pairingInvitations`, `trustedDeviceRelationships`, `devicePresence`, `fcmTokens`, `supportSessions` (+`signal/`), `config`, `liveLocations`, `locationAuthorizations`, `users/{uid}/locationHistory`, `placeAlerts`; catch-all deny. Cloudflare Worker (`cloudflare/killpush-worker.js`, 891 lines): `POST /notify` (Firebase ID-token auth, server-side re-validation, FCM data push with cross-tier idempotency), `POST /sweep` (SA-based zombie session cleanup — **dormant**: `crons = []` in wrangler.toml).

**Services:** `ScreenShareService` (mediaProjection FGS), `LocationShareService` (location FGS + PlaceAlertEngine in-process), `AssistService` (Accessibility remote control, epoch-gated), `PushTokenService` (FCM rotation), `SessionActionReceiver` (shade Allow/Deny).

**Quality:** 113 JVM unit tests (8 files, pure JUnit, zero Android deps) covering session staleness, movement classification, deep-link matrix (19 event types), place-alert engine, freshness/scope plan, notif center, device id, endedBy classification. **Zero instrumented/UI/ViewModel tests; no lint gate.** CI: `android-build.yml` (release unit tests + debug/release builds + AXML verify) and `android-pr-checks.yml` (debug unit tests + debug build). No Gradle wrapper committed.

## 3. Feature → backend traceability matrix (as implemented)

| # | Feature (what user sees) | Frontend behavior | ViewModel | Repository | Backend operation | Document(s) changed | Authorization (rules) | Notification | Next screen | On failure |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Create pairing code (Family/Guest) | QR plate + countdown | AddViewModel | PairingRepo.createInvitation | Firestore create | `pairingInvitations` (PENDING, raw `token` stored) | inviter-only create; TTL ≤10 min | — | PAIRED → wizard auto-open; CANCELLED → reset | phase stays PENDING + error |
| 2 | Scan / enter code (other phone) | QR scan or manual code, role preview | AddViewModel | PairingRepo.redeem | Atomic client transaction | invitation → PAIRED; `trustedDeviceRelationships` created | re-verified incl. `getAfter()`, guest window | — | Redeemed card → permissions | watchError / phase error |
| 3 | Revoke family link | confirm dialog | HomeViewModel | PairingRepo.revokeRelationship | kills pair's open sessions, then flips status | sessions → ENDED; rel → REVOKED | participant update, diff-fenced | — | Family list (row dims) | error surfaced |
| 4 | Remove / expire guest link | confirm dialog | HomeViewModel | PairingRepo.remove/expireGuestRelationship | delete (either) / status flip | rel deleted or → EXPIRED | delete: participant & guest-only | — | Family list | error surfaced |
| 5 | Ask for help | Ask button on member detail | HomeViewModel | SessionRepo.requestSession | Firestore create | `supportSessions` REQUESTED | helper-only; direction + rel ACTIVE + guest window + deadline bounds | Worker /notify → FCM to recipient | recipient: session-flow; helper: request status | cleanup of zombie asks ≤4 rounds |
| 6 | Allow & set up (consent) | consent hero → immersive flow | HomeViewModel | SessionRepo.grantSession | status → ACTIVE + sessionEndsAt | `supportSessions` | recipient-only, within deadline, ≤20 min, guest cap | answer push to helper | sequential permission windows → LIVE | deny path exists; expired → EXPIRED |
| 7 | Deny / Cancel | deny button / shade action | HomeViewModel | SessionRepo.deny/cancel | status → DENIED / CANCELLED | `supportSessions` | recipient / helper respectively | answer push | asker sees terminal state | rules rejection → error |
| 8 | End session (either side) | End button always visible | HomeViewModel | SessionRepo.endSession | status → ENDED (+endedBy) | `supportSessions` | either participant | — | session detail summary | UI-driven engine stop |
| 9 | Watch screen (helper) | SurfaceView + gestures | — | SignalingRepo + ScreenShareEngine | WebRTC offer/answer/ICE via `signal` | `supportSessions/{id}/signal` | aud-addressed; participant + ACTIVE only | — | LIVE helper view | diag sheet |
| 10 | Share screen (recipient) | mediaProjection consent | — | ScreenShareService → Engine | capture + signal | none (signal offers) | projection consent (Android) | — | RecipientShareCard LIVE | teardown on status flip |
| 11 | Remote touch control | overlay gestures | — | AssistService via data channel cmds | gesture injection | `signal` cmd/cmdack | epoch + 15 s freshness + rate caps | — | (same surface) | assist off → view-only |
| 12 | Grant location access | scope picker (ONCE/TEMP/UNTIL_STOP/WITH_HISTORY + retention) | — | LocationAuthzRepo grant upsert | create/fenced update | `locationAuthorizations` | owner-only; scope/expires coupling; revoke terminal | — | sharing checklist | offline flush queue |
| 13 | Start/stop location sharing | checklist + FGS | — | LiveLocationRepo + LocationShareService | fix writes/heartbeat | `liveLocations` (+history if WITH_HISTORY) | owner write; accuracy/movement/cadence gates | place alerts (tray) | map updates | stop deletes doc + revokes authz |
| 14 | View family location | map + chips | — | watchLiveLocation (screen-scoped) | listener | — read | pairingActiveWith OR authz feature gate | — | tracking detail | keyed retry |
| 15 | Location history | day chips, journey summary | — | LiveLocationRepo.readHistoryDay | bounded one-shot query | `users/{uid}/locationHistory` read/delete | retention-expiry-gated read | — | movement summary | delete owner-only |
| 16 | Places + alerts | CRUD + radius/cooldown | — | PlaceAlertRepo + PlaceAlertEngine | create/update/delete; in-FGS geofence | `placeAlerts` | owner-only, bounded | arrival/departure tray notif | places list | caps enforced |
| 17 | Presence | chips/badges | shell ticker | PresenceRepo heartbeat/watch | upsert + watch | `devicePresence` | own-write; paired read | — | badges degrade to "last seen" | best-effort beats |
| 18 | Push registration | automatic on sign-in | shell effect | PresenceRepo.registerFcmToken | upsert | `fcmTokens` | own, token shape-checked | — | — | best-effort |
| 19 | Session push | automatic after session writes | — | SessionPush → Worker /notify | ID-token auth + re-validation + FCM | session `killPush*` fields (admin) | server-side participant/state check | FCM data push | tap → session-flow / session detail | WorkManager retry ≤3 |
| 20 | Notification tap | tray/banner tap | DeepLinks bus | NotifCenter.notifRouteFor | local route map (19 types) | — | — | — | correct next screen (tested matrix) | unresolvable → Home fallback |
| 21 | Sign out | settings, last | shell teardown | stop sharing, stop services, delete presence+tokens | local cleanup | multiple | own data | — | AuthGate | — |
| 22 | Account deletion | **does not exist** | — | — | — | — | — | — | — | — |

## 4. Verified problems (Devil's Advocate pass — these are real, line-cited)

**Frontend / UX (F1–F12)**
- **F1 No onboarding/role guidance.** No Welcome/role/permission-priming exists; empty-Home landing for brand-new users; role (supported elder vs helper) only implied by the pairing chooser. (grep-verified; only `pw_intro`/`perm_route_intro` strings exist.)
- **F2 Duplicated live-location watcher code.** TrackingTab.kt:176–190 and TrackingDetailScreen.kt:98–112 copy-paste the same keyed-retry watcher block.
- **F3 Triplicated live-session surfaces.** HelperViewerSection / RecipientShareCard are embedded by both HomeTab (HomeTab.kt:192–213) and SessionDetailScreen (SessionScreens.kt:360–424); SessionFlowScreen's LIVE window (627–793) re-implements the recipient share stack a third time.
- **F4 Stale presence entries never removed from `ui.presence`** when relationships die (HomeViewModel.kt:190–193 vs 201–211).
- **F5 `retry()` is all-or-nothing** — restarts every listener and resets caches (HomeViewModel.kt:84–112, 218–227).
- **F6 Misplaced file:** MemberDetailScreen lives in `ui/home/FamilyScreens.kt` while the tab root is `ui/family/` — package structure contradicts the "one thing, one place" rule.
- **F7 Settings duplicates other tabs' jobs:** Device Mgmt tile merely routes to Family (SettingsTab.kt:129–139); `LocationSharingControls` embedded in BOTH Tracking and Settings (SettingsTab.kt:158–160).
- **F8 Event banner suppressed** during the immersive session flow (AppNav.kt:394) — events during a live flow are invisible.
- **F9 Language switch requires `Activity.recreate()`** (SettingsTab.kt:461–464) — full flash vs. theme's live switch.
- **F10 Legacy string reuse** (`nav_add_device` used for the pairing chooser CTA, TrackingTab.kt:150–152).
- **F11 Continuous 1.2 s permission poll** for the whole session-flow duration (SessionFlowScreen.kt:178–184), including the LIVE window.
- **F12 Top-bar PresenceChip semantics** reflect only this device's foreground (AppNav.kt:310–322) while sibling badges show counterpart presence — ambiguous to users.

**Backend / security (B1–B13)**
- **B1 Pairing token world-readable to any signed-in user.** `pairingInvitations.get` allows any signedIn (rules L153) while the doc stores the RAW 20-char token (PairingRepo L315–322; rules L183–184). Security rests on the 12-char doc id (~59.5 bits); the 80-bit token adds nothing against an in-project attacker. The in-code comment overstates the fence.
- **B2 `config` readable by all signed-in users** (rules L662): TURN relay credentials + Worker URL exposed to every account in the project.
- **B3 Dual-authority session schema.** Worker writes `killPushClaimAt/killPushSentAt/killPushStatus` (killpush-worker.js L496–502, 576–584, 814–823) — fields outside the rules' `hasOnly` list; the ruleset no longer describes half the session doc.
- **B4 Mid-share capture continuation.** Neither `ScreenShareService` nor `ScreenShareEngine` observes the session doc; capture stops only when the composed UI reacts (SessionViewer L150–156 / 647–653). With the app backgrounded, the mediaProjection FGS can keep capturing past `sessionEndsAt` (rules only block NEW signaling).
- **B5 Guest-link EXPIRED flip is client-lazy only** (PairingRepo L638–649); the Worker never transitions relationships. Access itself still dies on time (every gate re-checks `guestExpiresAt`), but status labels can lag forever.
- **B6 Expired locationHistory is storage-leaked by design** — reads are retention-gated but physical deletion depends on the owner returning (LiveLocationRepo L729–748).
- **B7 Signal delete is participant-wide, not aud-scoped** (rules L650–652) — in-session DoS surface between participants.
- **B8 `users/{uid}/devices` rules are vestigial** — no writer exists in current code.
- **B9 locationAuthorizations upsert is read-then-write, not transactional** (LocationAuthzRepo L306–356); revoke racing a grant is last-writer-wins inside the field fence.
- **B10 Asymmetric client/server bounds** (by design, margins: ask 4/5 min, session 15/20 min, guest 2 h/3 h) — coherent but undocumented as a contract.
- **B11 Worker `/sweep` uses one shared bearer secret** and is dormant (`crons = []`) — the zombie-session and lazy-expiry safety nets are effectively OFF in production.
- **B12 Sign-out leaves local `LocationHistoryLog` + `Nicknames` prefs** on shared devices (AppNav L851–887 clears other caches only; documented as non-PII).
- **B13 No account-deletion path exists anywhere** (also a Play-policy compliance risk).

**Quality / process (Q1–Q5)**
- **Q1 Zero instrumented/UI/ViewModel tests** (113 JVM tests only, `app/src/androidTest` does not exist); two-device verification is a manual Owner checklist only.
- **Q2 No lint/ktlint/detekt gate.**
- **Q3 No Gradle wrapper committed** (CI installs Gradle 8.9; flagged P0 in `docs/audit/NOTIFICATION_MAP_UI_PIPELINE_FOLLOWUP.md`).
- **Q4 Localization long-tail:** ~30 English-copy values per non-bn locale (crash_*, up_*, cd_map_zoom_*, demo strings).
- **Q5 Deferred features** (documented, honest): recipient-LIVE frame-gating is a PROPOSAL only (`RECIPIENT_LIVE_FRAME_EVIDENCE_PROPOSAL.md`); remote taps not TalkBack-operable; locationAuthz "grant wizard" for member-level grants unbuilt; per-category notification toggles absent.

## 5. What already works well (must not be broken)

1. Rules-as-final-authority with negative-probe suites (76/76 probes; byte-exact published rules).
2. Explicit per-session consent doctrine: pairing ≠ permission; session doc grants nothing by itself; guest windows enforced at every gate.
3. Quota discipline: ONE shared HomeViewModel listener set; screen-scoped location watchers; one-shot reads; bounded queries.
4. Honest state derivation: ServerClock-based staleness, LIVE/STALE/OFFLINE thresholds, presence degradation, `classifyEndedBy`.
5. Deep-link integrity: 19 event types → resolvable routes, tested; unresolvable → Home fallback (no dead ends — verified, no TODO() placeholders remain).
6. Mature documentation discipline (27 docs, worklog through §114).

## 6. Audit conclusion (what this implies for the redesign)

The application is **functionally deep and honest, but structurally incomplete as a product**: it lacks the front door (onboarding/roles), duplicates its most complex surfaces (live session UI), leaves three state flips to laziness (guest expiry, session zombies, history retention), runs its safety-net Worker unactivated, and has no account lifecycle end (deletion). None of these require a new backend platform — they require **finishing the state machine authority layer and the journey layer on top of the existing, well-guarded Firestore substrate**. That conclusion drives the Option A/B/C evaluation in `NEW_BACKEND_ARCHITECTURE.md`.

**Unresolved / decision items for the Owner:** disposition of the unpushed wave branch; whether to keep Clear Skies as the visual base (this prompt says do not blindly reuse — three fresh concepts are proposed in `NEW_UI_DESIGN_SYSTEM.md`); whether to activate the Worker cron (cost ≈ nil; decision recorded in ADR-06); App Check adoption (deferred, ADR-09).
