# USABILITY COMPLETION AUDIT — Current State

**Repo:** `psfaruk/family-remote-support` · **Audited:** `main` @ `d414c7f` (Merge PR #4 — Clear Skies redesign, parent `3d5bbe6`) · **Version:** v0.57.0 / versionCode 79
**Date:** 2026-11-27 · **Working branch for the wave:** `feature/usability-completion-wave` (created from `d414c7f`)
**Method:** three parallel read-only exploration agents (① UI screens & navigation, ② data/services/security/tests, ③ localization & accessibility) + direct reads of all seven required documents (`NEW_UI_ARCHITECTURE_AUDIT`, `NEW_UI_DESIGN_SPEC`, `NEW_UI_REDESIGN_CHANGE_REPORT`, `FRONTEND_ARCHITECTURE`, `NAVIGATION_MAP`, `LIVE_LOCATION_ARCHITECTURE`, `TEST_PLAN`) + direct grep re-verification of every drift-critical claim. **Current source is the authority; no old documentation was trusted blindly.**
**Code changes in this phase: none (docs-only).**

---

## 1. Executive summary

The Clear Skies redesign is real and merged: the shell (per-screen top-bar titles, bell unread badge, presence chip, one event banner), the unified component language (list tiles, chips, sheets, SecureQrPlate), and the defect fixes (re-pair affordances, filter-chip wrapping, ON_RESUME permission refresh, mark-read label, InfoSheet diagnostics) are all present in source. The redesign change report's own honest limitation list checks out — every item on it is still true today.

What remains is exactly what this wave is for — **feature completion, not restyling**. Three subsystems have complete, rules-hardened engines and repositories but **zero user-facing surface**: Places (CRUD engine + notifier + rules, no screen), location history (append/read/delete/retention API, no consumer, route renders a WIP placeholder), and the map (osmdroid dependency + App-level tuning, no `MapView` in any composable). Worse, the location **scope/retention machine is unreachable from the UI**: no screen ever calls `setScopeKind` / `setRetentionKind` / `grantLocationAuthorizations`, so the shipped app silently runs "share until stopped" with retention "none" — history is never recorded and authorization documents are never created. A first-time user cannot choose "share once" or "share temporarily" even though the whole backend for it exists and is enforced by Firestore rules.

On top of that sit a handful of integrity defects that betray the "answer the 9 questions without technical knowledge" bar: a place-alert notification-center tap lands on a "This section arrives with its next update" placeholder; the screen-share foreground notification opens the app with no route; sign-out leaves the presence doc, FCM token and location authorizations behind (teardown helpers exist but are never invoked); the "ended by" row can render a raw uid; and the 13 non-Bengali locales see English in the notification tray (45 missing keys + ~91 untranslated values each).

### Severity snapshot

| Area | Verdict |
|---|---|
| Shell, navigation graph, deep-link guards | Strong — route table sane, `goRoute` tab-truth + never-dead-end contracts intact, matrix-tested |
| Home / Family / Pairing / Settings screens | Working and senior-legible post-redesign; small polish items only |
| Tracking experience | **Backend complete, user surface thin** — no map, no scope picker, no places, no history UI |
| Remote support journey | Strong on helper side (frame-gated LIVE); recipient LIVE is peer-connection-derived (engine-truth issue → separate proposal) |
| Notification integrity | Center good; tray strings localized only in bn+en; two routing inconsistencies |
| Accessibility | 48dp/1.3×-scale discipline good; TalkBack semantics nearly absent (roles/onClickLabel = 0 usages) |
| Localization | bn ≈ 100%; 13 locales ≈ 83% real parity (45 missing + ~91 untranslated keys each) |
| Firestore quota discipline | Preserved (one shared listener set verified; zero duplicates running) |
| Tests | 94 JVM cases / 6 files; zero Compose/instrumented; device matrix Owner-manual |

---

## 2. Current architecture & version

- **Build:** applicationId `com.family.remote.support`, versionCode 79 / versionName "0.57.0" (app/build.gradle.kts:331–332); minSdk 26, targetSdk/compileSdk 34, Kotlin 2.0.20, AGP 8.5.2, Compose BOM 2024.09.03, Material 3, Navigation-Compose 2.8.2, firebase-bom 33.4.0, stream-webrtc-android 1.3.8, **osmdroid 6.1.18 present** (app/build.gradle.kts:493), work-runtime 2.9.1. ARM-only ABIs; R8 minify on; release signed in CI.
- **App shape:** single-activity (`MainActivity` slim: locale wrap + NotificationsLog.load + DeepLinks.park + `AppTheme { RootShell() }`), 4 bottom tabs (Home · Family · Tracking · Settings) + root-pushed Notifications screen; 19 registered routes (route table evidence in AppNav.kt:119–195 + 642–851).
- **State:** exactly two ViewModels — shared `HomeViewModel` (sessions ×2, relationships ×2, one presence listener per live link, config prewarm; reused by all seven consuming screens) and `AddViewModel` (pairing FSM + one invitation listener). Everything else: singletons/buses (`ScreenShareEngine`, `NotificationsLog`, `LangPrefBus`, `ThemePrefBus`, `DeepLinks`, `EventBannerBus`).
- **Data:** repository objects (PairingRepo, SessionRepo, SignalingRepo, LiveLocationRepo, LocationAuthzRepo, PlaceAlertRepo + PlaceAlertEngine, PresenceRepo, ConfigRepo, NotificationsLog) — no interface layer (acceptable at current size; add only when a real test need appears).
- **Services:** ScreenShareService (mediaProjection FGS), LocationShareService (location FGS), AssistService (AccessibilityService gesture injector), PushTokenService (FCM). SessionActionReceiver (shade Allow/Deny).
- **Backend:** Firebase Auth (Google Credential Manager + email/password), Firestore (db "default"), FCM data messages, Cloudflare Worker `/notify` (ID-token auth), `/sweep` (manual), `/health`; Worker crons parked (`crons = []` per quota directive).
- **Firestore listener census (all 9 `addSnapshotListener` sites):** signal queue (active rounds), invitation doc (pairing), relationships ×2, sessions ×2, SessionNotifier's REQUESTED watcher (**dead — `start()` never called**), liveLocations doc (screen-scoped on tracking detail), devicePresence per link. **No duplicate listeners actually run; the one-set-for-the-whole-app claim is substantively true.**
- **CI:** `android-build.yml` (main: testReleaseUnitTest + assembleDebug/Release + AXML verify + artifacts), `android-pr-checks.yml` (PR: testDebugUnitTest + assembleDebug + artifact), `kill-push.yml` (manual only). **No lint step.**
- **Localization machinery:** `LangPrefBus` (default **bn**, 15 locales, `wrap` in attachBaseContext), digits via `Fmt.appLocale`, notifiers wrap before `getString`.
- **Tests:** 94 JVM cases in 6 files (DeepLinkMatrix 5, DeviceId 6, MovementClassifier 25, NotifCenter 25, PlaceAlertEngine 20, SessionStale 13). No androidTest/, no Compose UI tests. Sandbox has **no Android SDK this session** → CI is the only build/test gate.
- **Worklog:** §105 (redesign) is the last entry; no post-redesign entries exist.

---

## 3. Working features (verified at source level)

| Feature | Evidence |
|---|---|
| Google + email/password auth, reset, localized error mapping | AuthGate.kt (Credential Manager + 3 modes) |
| Pairing: family + guest, QR show/scan + manual code, 5-min TTL, claim-token verified server-side, cancel/expire/paired states, copy/share/save QR | PairingRepo.kt:282–754, PairScreen/ScanScreen FSMs |
| Relationships: create/revoke (session-killing), guest expiry ≤3 h rules-bound, re-pair for dead links, nickname editor | PairingRepo.kt:580–647, FamilyScreens.kt |
| Session consent machine: ask/allow/deny/cancel/expire/end, both-direction family asks, answer TTL 4 min, ACTIVE TTL 15 min, rules-mirrored | SessionRepo.kt, rules:479–583 |
| Screen share + remote control: recipient MediaProjection gate, helper viewer (Back/Home/Recents/TypeBox/data-saver), **helper-side LIVE frame-gated** (first decoded frame, ScreenShareEngine.kt:528–532), auto-retry ×3, gestures armed only while LIVE | ScreenShareEngine.kt, SessionViewer.kt |
| 5-window immersive permission flow (CONSENT→NOTIF→ASSIST→BATTERY→SHARE→LIVE, auto-skip granted) | SessionFlowScreen.kt |
| Live location sharing: FGS + acceptance gates (interval/25 m/accuracy), stop/revoke path, freshness labels LIVE(≤90 s)/STALE(≤10 min)/OFFLINE, open-in-maps, detail screen retry with keyed listener restart | LocationShareService.kt, TrackingDetailScreen.kt:251–262 |
| Notification center: persisted local log (100-cap), category filters (FlowRow, ≥48dp), per-row + tap mark-read, mark-all, clear-history, unread count + 99+ badge, unknown events get generic localized label | NotificationsScreen.kt, NotifCenter.kt |
| FCM asks with shade Allow/Deny + 9-s goAsync, result notifications, kill-push Worker (manual), token rotation | AskNotifier.kt:138–380, PushTokenService.kt, cloudflare/killpush-worker.js |
| Place-alert engine (enter/exit, 25 m hysteresis, cooldowns, toggles) + repo CRUD + owner-only rules + JVM tests | PlaceAlertEngine(Test).kt, PlaceAlertRepo.kt, rules:886–963 |
| Deep-link integrity: route resolution fallback→home, owning-tab push, DeepLinkMatrixTest parity guard in CI | AppNav.kt, DeepLinkMatrixTest.kt |
| 15 locales, bn fresh-install default, locale-wrapped notifications | Lang.kt:33–89, values-bn |

---

## 4. Incomplete / unwired features (backend exists, user surface absent or dead)

The core of this wave. Each item: **backend state → missing user surface**.

1. **Places UI — none.** Engine + repo + rules + notifier complete (`readSavedPlaces`/`createSavedPlace`/`updateSavedPlace`/`deleteSavedPlace`, radius 50–1000 m, cooldown 5–120 min, cap 20, owner-only rules). **Zero call sites from any composable.** Route `tracking/places` renders the `WipTab` placeholder (AppNav.kt:816–822). A place-alert tray notification taps to the real Tracking tab root (PlaceAlertRepo.kt:400–407), but the **notification-center row for the same event routes to the WIP placeholder** (NotifCenter.kt:137) — a real feature's tap dead-ends on "This section arrives with its next update."
2. **Location-history UI — none.** Full backend: `writeHistoryRecord` (LiveLocationRepo.kt:217–252), day query ≤1000 docs (`readHistoryDay` :562–594), delete today/all (:673–716), retention enforcement on every read (rules:811–882). **Zero UI consumers**; route `tracking/{relId}/history` is a WipTab that is **unreachable** — the `trackingHistory()` route helper (AppNav.kt:170) has zero callers.
3. **Map — none.** osmdroid dependency + `App`-level tuning exist (App.kt:53–60), but **no `MapView` in any composable** (only import in App.kt:6). 7 dead map strings (`map_style_*`, `place_pick`, `cd_map_zoom_*`, `set_demo_preview_sub`) + 4 dead drawables remain from the removed map UI. NAVIGATION_MAP still promises the opposite.
4. **Location scope/retention picker — unreachable.** `LocationSharingPrefs.setScopeKind` / `setRetentionKind` / `grantLocationAuthorizations` have **zero call sites** (grep-verified). Shipped behavior is effectively UNTIL_STOP + retention NONE → **history is never recorded via normal flows and `locationAuthorizations` docs are never created**; counterpart reads ride the legacy pairing branch of the rules (rules:679–684). The redesigned `LocationSharingControls` writes only enable + interval. The prompt-required "share once / temporarily / until stopped" explanation-and-choice surface does not exist.
5. **SessionNotifier — dead code.** `start()` has zero call sites. A backgrounded recipient's ask depends entirely on FCM `/notify` (SessionPush) + killed-app fallback; if `config/notify` is unset, nothing appears.
6. **Local transition recorders — dead.** `recordSessionTransitions` / `recordRelationshipTransitions` / `recordGuestExpiryWarnings` (NotificationsLog.kt:176/233/282) have zero call sites (grep-verified) → the notification center is thinner than designed: only ask/answer/result notifications and place alerts actually log events; pairing/relationship/presence/sharing events never fire locally.
7. **SessionPush setup probe — dead.** `setup`/`probeSetup` (SessionPush.kt:84–87, 205–208) written for a Settings row that doesn't exist.
8. **Sign-out teardown gap (new finding).** AppNav.kt:830–837 clears only NotificationsLog + DeepLinks before `signOut()`. `deleteOwnPresenceAndToken` (PresenceRepo.kt:194), `revokeLocationAuthorizationsOnStop` (LocationAuthzRepo.kt:208), `clearSavedPlacesLocalCache` (PlaceAlertRepo.kt:344) and sharing stop are **never invoked on sign-out** — stale presence doc + FCM token persist after sign-out.
9. **Screen-share FGS notification has no deep link** (ScreenShareService.kt:111–116 — bare MainActivity intent, the only notification that doesn't route).
10. **Dead helpers:** `expireGuestRelationship` (PairingRepo.kt:636) and `cancelPeriodicHeartbeat` (PresenceRepo.kt:254) defined, never called (guest docs stay ACTIVE until manually removed; expiry is rules/guestLive-enforced — acceptable, but document).

---

## 5. UI/UX problems (post-redesign, 60-year-old lens)

**Home** — in good shape: greeting, honest status grid, incoming-request hero (who/model/countdown/Allow/Deny), live-session card, recipient share surface, awaiting-own-ask card, recent activity, calm empty state — all present (HomeTab.kt:165–237, 263–764). No structural changes needed; keep as-is this wave.

**Family & member detail** — structure matches the required A–D sections (person/device, what-you-can-do, access/privacy with confirmations, history). Gaps: no "view this person's location" entry (location lives only in the Tracking tab); history D-section shows session history only.

**Pairing journey** — complete (chooser with explainer + tone-coded family/guest cards → create/scan → progress/countdown/QR copy/share → paired/expired/cancelled → auto-wizard). Honors "pairing grants nothing" (legend + permissions hand-off). No changes required.

**Tracking (the major gap)** — tab root = own-sharing controls + checklist + partner list (name + presence badge only); detail = facts + freshness + open-in-maps. Missing: the map, member-selector, scope choice (see §4.4), and **TrackingTab has no error/retry branch** (loading skeleton only; Home/Family have ErrorPanel).

**Remote support** — helper-side state ladder honest (preparing → watch-door → LIVE frame-gated; reconnect shown as engine info + auto-retry; gestures disabled unless LIVE). Remaining: recipient LIVE derives from `PeerConnectionState.CONNECTED` (ScreenShareEngine.kt:1187–1189) — **an engine-truth change that this wave must NOT smuggle in** (proposal doc only, per master prompt §7); flow ✕ carries "Cancel" semantics (SessionFlowScreen.kt:315); nav-injection 3-button row tight at 360dp/1.3× (SessionViewer.kt:206–219); remote-touch overlay has no semantic role (TalkBack cannot operate remote taps); "ended by" can render a raw uid (SessionScreens.kt:295).

**Notifications** — center solid. Tray: `notif_result_open_app` looked up on the raw appContext locale (AskNotifier.kt:318/347/364 — mixed-locale body glue); engine banner strings hardcoded bilingual EN+BN (ScreenShareEngine.kt:1700–1736, SessionRepo.kt:147–250) — untranslated for 13 locales.

**Settings** — five groups per spec, ON_RESUME refresh landed, destructive actions confirmed, no internal identifiers exposed. NAVIGATION_MAP's "per-category notification toggles" do not exist (only the test-notification row) — documentation drift, and per-category toggles are **not** advertised in-app (honest).

---

## 6. Accessibility problems

- **`Modifier.semantics{}` / `Role.Button` / `onClickLabel` usage: zero in the entire UI tree.** Custom clickable surfaces — notification rows (NotificationsScreen.kt:205–258), list tiles (Cards.kt:169/254/383), BigButton (Buttons.kt:177), language rows (SettingsTab.kt:457) — announce as bare clickable text with no role/action label.
- Unread state in notification rows is an 8dp dot + "New" chip — the dot is color-only (chip mitigates; expose read/unread semantically).
- Glyph-only meanings: `⏳` (Badges.kt:131) and `✓` (PermissionWizard.kt:462) announce nothing useful.
- Remote-touch overlay (SessionViewer.kt:421–457) has no semantic role — TalkBack users cannot operate remote control; document as limitation, provide stop/end alternatives.
- Covered well: bottom-bar items (text labels), back/bell icons (cd_*), End/Allow/Deny as text buttons, QR plate (cd_pairing_qr + caption).
- **Font scaling: LOW risk** — no fixed heights on text containers; `heightIn(min=48/52dp)` floors everywhere; `singleLine` only on input fields.
- 360dp: flex-based cramping only (nav-injection row, consent Allow/Deny pair, notification row) — no overflow cases found.
- Dead a11y keys: `cd_map_zoom_in/out`, `cd_details`, `cd_notifications` exist in strings.xml but are referenced by no code.

---

## 7. Navigation problems

1. `tracking/places` and `tracking/{relId}/history` are **WipTab placeholders**; the places one is reachable from a live event (place-alert notification-center row) → the only genuine "real notification → dead end" in the app.
2. History route is **unreachable** (`trackingHistory()` helper: zero callers) — a registered destination no user can visit.
3. Screen-share FGS notification opens the app with no route (see §4.9).
4. `titleResForRoute` for the history pattern resolves to plain "Tracking" (AppNav.kt:626) — correct once the screen becomes real.
5. Everything else verified good: tab-truth (`tabForRoute`, `goRoute`), never-dead-end fallback, `isResolvable` covers all patterns, DeepLinkMatrixTest guards notification-route parity in CI, cold-start + onNewIntent deep links work.

---

## 8. Localization parity report (rechecked — the gap was NOT resolved)

Baseline `values/strings.xml`: **832 keys** (4 `translatable="false"`). 14 locale folders + baseline = 15 shipped languages.

| Locale | Keys present | Missing vs baseline | Real untranslated values (long English copies) | Effective parity |
|---|---|---|---|---|
| **bn** | 828 | **0** (only the 4 non-translatable absent, by design) | 0 | **≈100%** |
| ar, de, es, fr, hi, id, ja, ne, pt, ru, tr, ur, zh (each) | 783 | **49** (45 translatable + 4 non-translatable) | ~91–92 | **≈83%** |

**All 13 non-bn locales miss the identical 45-key set** (set-equality verified). The 45 keys (34 notification-UX + 11 misc):

`loc_notif_channel_desc, loc_notif_channel_name, loc_notif_stopped_body, loc_notif_stopped_title, nick_hint, nick_label, nick_save, nick_saved, notif_allow, notif_answered_allowed_body, notif_answered_allowed_title, notif_answered_cancelled_body, notif_answered_cancelled_title, notif_answered_denied_body, notif_answered_denied_title, notif_banner_close, notif_banner_view, notif_deny, notif_ev_cancelled, notif_ev_denied, notif_ev_family_revoked, notif_ev_guest_expired, notif_ev_guest_expiring_soon, notif_ev_guest_removed, notif_ev_pairing_approved, notif_ev_pairing_invited, notif_ev_place, notif_ev_presence_offline, notif_ev_presence_online, notif_ev_rel_revoked, notif_ev_sharing_perm_lost, notif_result_allowed_body, notif_result_allowed_title, notif_result_denied_body, notif_result_denied_title, notif_result_failed_body, notif_result_failed_title, notif_result_open_app, reg_in_progress, set_dead_alerts, set_dead_alerts_off, set_dead_alerts_on, set_dead_alerts_unknown, set_demo_preview, set_demo_preview_sub`

Consequences: **tray notifications render English in 13 locales** (Allow/Deny shade actions included); plus ~91 long untranslated values per locale (`loc_status_*`, `setup_explain_*`, `place_notif_*`, `cd_*`). No Compose `Text("…")` literal exists in `ui/` (0 of 239 calls — discipline is excellent); the only user-facing literals are the bilingual EN+BN hardcodes in ScreenShareEngine.kt:1700–1736 and SessionRepo.kt:147–250, and the raw-uid `endedBy` fallback (SessionScreens.kt:295). `strings.xml:16` comment still says "Default locale = ENGLISH (Owner: app opens in English)" — contradicts Lang.kt:42 (`DEFAULT_TAG="bn"`) and `set_lang_info` — a doc-comment drift to fix alongside.

---

## 9. Performance & quota risks

- `watchRelationships` (PairingRepo.kt:542–554) is **still uncapped** (no `.limit()`; session watchers are limited to 10) — add `.limit(50)` safety, harmless at family scale.
- Planned UI must not add listeners: places list/history/map read paths must be screen-scoped one-shot or single-doc watchers (the sanctioned TrackingDetailScreen pattern), reusing the existing HomeViewModel relationship set for member selection. **No background polling.**
- History delete-all enumerates in 200-doc batches — needs honest progress copy when the UI lands.
- SessionFlow's 1.2 s ON_RESUME permission poll — bounded, documented, keep.
- WebRTC setup on main thread (engine :143) — accepted risk, engine wave only, out of scope here.
- Location cadence gates (interval + 25 m + accuracy) unchanged — do not regress.

---

## 10. Security-sensitive flows (preserve; plus current findings)

**Must not be weakened (verified present and rules-mirrored):** per-session consent (grant only by recipient within deadline); pairing grants no session access; guest TTL ≤3 h + 2-min claim freshness; revocation terminal + kills open sessions; remote commands only within ACTIVE unexpired sessions, epoch-gated, payload-capped, 25/s flood cap; MediaProjection per-session gate; Worker ID-token auth; secrets only in Worker runtime (no SA keys in repo — scan clean); APK carries no secrets (google-services.json = public client config by Firebase design).

**Findings this wave should treat (client-side only, no rules change needed):**
1. **Sign-out teardown gap** (§4.8) — privacy/hygiene regression; fix by invoking the existing cleanup helpers.
2. **Raw uid in "ended by"** (SessionScreens.kt:295) — display "this device"/nickname instead.
3. `AskNotifier` locale-wrap nit (§5) — wrap before resource lookup.
4. Old audit §7.1/§7.2/§7.4 security items (token readable in invitation doc; legacy liveLocations read path; REQUESTED→EXPIRED writer) remain **deliberately out of scope** — each requires a rules change + the probe battery; never bundle into UI commits.

**Rules delta needed by this wave: NONE.** Places CRUD, history reads/deletes, scope/retention writes all ride existing, probe-verified rules blocks (rules:811–963, prefs-based scopes read by the service).

---

## 11. Documentation drift (old findings re-marked)

Vocabulary: **Fixed** · **Still present** · **Partially implemented** · **No longer relevant** · **Needs physical-device verification**.

### 11a. `NEW_UI_ARCHITECTURE_AUDIT.md` findings → current status

| Old finding | Status now |
|---|---|
| §3.1 SessionNotifier dead | **Still present** (start() zero callers) |
| §3.2 record*Transitions unwired | **Still present** (grep: definitions + KDoc only) |
| §3.3 EventBannerBus uncollected | **Fixed** (EventBannerHost in shell) |
| §3.4 bell badge / presence chip missing | **Fixed** (top bar; count from NotificationsLog flow) |
| §3.5 WipTab dead-end from place-alert | **Still present** (worse than doc'd: both routes; one reachable) |
| §3.6 dead QuickActionTile/PermissionDeniedPanel | **Fixed** (deleted) |
| §3.7 add/progress kind hardcoded | **Fixed** (kind pass-through) |
| §3.8 45-key l10n lag | **Still present** (identical 45-key set verified) |
| §4.1 two title systems / §4.2 8× transitions / §4.3 card split | **Fixed** (top-bar titles; 4 transition fns; one tile language) |
| §4.4 End-session copy-paste ×3 | **Partially implemented** (End present on all 4 ACTIVE surfaces; single-component unification unverified — visual check pending) |
| §4.5 stale readPerms() | **Fixed** (ON_RESUME refresh in Settings/Tracking) |
| §5.4–5.12 (status tiles, double errors, glue, re-pair, nickname, QR theme, scan dialog, CTA) | **Fixed** (verified per screen read) |
| §5.13 no map | **Still present — top priority of this wave** |
| §5.14 watchError dead-end | **Fixed** (RetryRow + keyed restart) |
| §5.16 recipient LIVE | **Still present** (engine-truth; proposal doc in this wave, no engine change) |
| §5.17 diag tail / §5.19 SelfPreview height | **Fixed** (InfoSheet; heightIn 120–220) |
| §5.20 nav-injection row guard | **Partially implemented** (flex layout; 360dp/1.3× cramping remains) |
| §5.21 ✕ "Cancel" label | **Still present** |
| §5.22–5.27 (mark-read OK, dot, chips, raw type, tiles, perms) | **Fixed** |
| §5.28 l10n + strings.xml:16 comment | **Still present** (comment re-verified at line 16) |
| §5.29 a11y bundle | **Partially implemented** (labels fixed; roles/semantics still zero) |

### 11b. `NEW_UI_REDESIGN_CHANGE_REPORT.md` limitations → all five confirmed **still true** (map deferred; recipient LIVE; 45-key lag; WipTab places; device matrix Owner-manual).

### 11c. Other documents

| Document | Drift |
|---|---|
| `NAVIGATION_MAP.md` | Claims `tracking` root = "osmdroid map + authorized markers + device selector sheet + all states" → **map absent, no selector, no error state**. Claims `add/guest` offers "scope+duration" → **no scope UI**. Claims `settings/notifications` "per-category toggles" → **absent**. Claims notification center carries "pairing, status change, sharing on/off, permission attention" events → **only ask/answer/result + place alerts fire**. History/places "(WIP placeholder — later wave)" rows are accurate. |
| `LIVE_LOCATION_ARCHITECTURE.md` | Header claims "Tracking tab map … shipped (M5.c)" → **map absent**. §4 "No history — one mutable doc" → **superseded**: full history/retention backend exists (unwired). Freshness thresholds (LIVE <2 min/STALE <5 min) → **code uses 90 s/10 min**. "Consent sheet (purpose + scope)" → **scope never shown**. |
| `FRONTEND_ARCHITECTURE.md` | **No longer relevant** as current-state reference (planning-era, v0.29.0 baseline; superseded by §93–105 waves). Retain as history. |
| `IMPLEMENTATION_STATUS.md` | Header still points at "W3 shipped v0.51.0/71 … waves W3–W8 follow" → **stale** (real: v0.57.0/79 + redesign merged). Historical tracker; update header or mark historical. |
| `TEST_PLAN.md` | Environment matrix still honest **except** "sandbox full gradle gates" capability was lost with the recycled sandbox (no Android SDK present this session) — CI is the only gate. Rules probes = historical green records. |
| `strings.xml:16` | "Default locale = ENGLISH" comment contradicts bn-default reality. |

---

## 12. Prioritized recommendations

| # | Priority | Recommendation | Phase |
|---|---|---|---|
| 1 | **P0** | Tracking completion: real osmdroid map surface + member selector + bottom info panel + freshness; honest offline/no-permission/empty states | 2 |
| 2 | **P0** | Location scope picker (once/temporary/until-stopped + history scope & retention) in plain language before enabling; stop always visible | 2 |
| 3 | **P0** | Places UI (list/add/edit/delete, radius, arrival/departure, active status) + fix both place-alert routes to open the real screen | 3 |
| 4 | **P0** | History UI (period picker, records, journey, delete within retention design) + wire `trackingHistory()` + member-detail entry | 3 |
| 5 | **P0** | Sign-out teardown (presence/token/authz/places-cache cleanup) | 1 |
| 6 | **P1** | Notification integrity: FGS share deep link; notif-row semantics; endedBy guard; AskNotifier locale wrap; ✕ label | 1/5 |
| 7 | **P1** | Remove dead code with quota note (SessionNotifier, SessionPush probes) or wire with explicit quota review — **recommend removal** | 5 |
| 8 | **P1** | Translate 45 keys ×13 locales + backfill highest-visibility untranslated values; extract EN+BN literals to resources | 6 |
| 9 | **P1** | TalkBack roles/onClickLabel + unread-state semantics + glyph labels | 6 |
| 10 | **P1** | Recipient-LIVE frame-evidence technical proposal (doc only; no engine change) | 4 |
| 11 | **P2** | `watchRelationships` `.limit(50)`; TrackingTab error branch | 7 |
| 12 | **P2** | Dead-key/drawable pruning for the map wave's reuse (cd_map_zoom_*, map_style_*, 4 drawables) — reuse where the map lands | 2/7 |

---

## 13. Exact files that need changes

| Phase | Files |
|---|---|
| 1 — UX & hygiene | `ui/nav/AppNav.kt` (sign-out teardown wiring), `ui/tracking/TrackingTab.kt` (error branch), `ui/home/SessionScreens.kt` (endedBy guard), `ui/home/SessionFlowScreen.kt` (✕ label), `AskNotifier.kt` (locale wrap), `ScreenShareService.kt` (deep link), `ui/notifications/NotificationsScreen.kt` (row semantics), `ui/home/FamilyScreens.kt` (location entry tile), strings ×15 |
| 2 — Tracking completion | `ui/tracking/TrackingTab.kt` (map root), **new** `ui/tracking/TrackingMap.kt`, `ui/components/LocationSharingControls.kt` (scope/retention picker + explainers), `LiveLocationRepo.kt` (expose scope getters for UI — read-only), `ui/tracking/TrackingDetailScreen.kt` (freshness helper shared), strings ×15 |
| 3 — Places & history | **new** `ui/tracking/PlacesScreen.kt` + editor sheet, **new** `ui/tracking/HistoryScreen.kt`, `ui/nav/AppNav.kt` (real routes + titles + WipTab removal), `NotifCenter.kt` (place_alert → places screen), `NotifCenterTest.kt` + `DeepLinkMatrixTest.kt` (route-guard updates), strings ×15 |
| 4 — Remote support | **new** `docs/RECIPIENT_LIVE_FRAME_EVIDENCE_PROPOSAL.md`, `ui/home/SessionViewer.kt` (nav-injection row, overlay semantics statement), strings ×15 |
| 5 — Notification/nav integrity | `SessionNotifier.kt` (delete), `SessionPush.kt` (dead probes removal), `AskNotifier.kt` KDoc, tests |
| 6 — L10n & a11y | 14 `values-*/strings.xml` (45 keys + backfill), `ScreenShareEngine.kt` + `SessionRepo.kt` (literal extraction), semantics pass across `ui/`, `values/strings.xml:16` comment |
| 7 — Reliability | `PairingRepo.kt` (limit 50), map lifecycle/offline hardening, `TrackingTab.kt` |
| 8 — Verification | `docs/USABILITY_COMPLETION_CHANGE_REPORT.md`, test inventory, worklog |

---

## 14. Test inventory (baseline as-found)

94 JVM cases / 6 files (all run in CI on every PR + main push): DeepLinkMatrixTest 5 · DeviceIdTest 6 · MovementClassifierTest 25 · NotifCenterTest 25 · PlaceAlertEngineTest 20 · SessionStaleTest 13. Zero Compose/instrumented tests; physical matrix is the Owner's two-phone checklist (never claimed as done).

**This wave adds (as pure-JVM where possible):** freshness label thresholds (extract shared logic), scope-picker state mapping (LocationSharingPrefs), places route resolution, notif-center place_alert re-route, history route resolution, endedBy fallback. Existing DeepLinkMatrixTest/NotifCenterTest literal guards must be updated **in the same commit** as any route change (repo contract).

---

## 15. Honesty ladder (how claims will be marked)

**Implemented** (code exists) → **Unit-tested** (JVM case green) → **CI-verified** (PR/main workflow green) → **Visually inspected** (rendered screenshot review — **not possible in this sandbox; will be Owner's screenshots**) → **Physically device-tested** (Owner's two phones only) → **Deferred** (documented with reason). No step may be claimed without evidence; a device-verification item is never silently promoted to "verified".

---

*Audit compiled 2026-11-27 from full current-source exploration at `d414c7f`. Corrections tracked in worklog §106+. Next: `docs/USABILITY_IMPROVEMENT_PLAN.md` (binding phase plan) — implementation gated on this audit, per master prompt.*
