# NEW UI / ARCHITECTURE AUDIT — Family Remote Support

**Version audited:** v0.57.0 / versionCode 79 (commit 8ff50f9, main)
**Audit method:** full read of all 64 Kotlin files (~21,300 lines), firestore.rules (~960 lines), Cloudflare Worker (890 lines), AndroidManifest, Gradle config, both CI workflows, all 5 test files (89 cases), all 15 locale string files, README, NAVIGATION_MAP, worklog §55–§104.
**Rule of engagement honored:** nothing below is claimed as "working" without having been read at source level; CI-verified facts are marked (CI). Physical-device facts are explicitly marked NOT verified.

---

## 1. Executive summary

The application is **functionally deep and security-mature but UX-shallow**. The backend layer (pairing, sessions, location authorization, Firestore rules, WebRTC engine, kill-push worker) has been hardened through 104 audited worklog waves and is the strongest part of the product. The UI layer has been restructured repeatedly under time pressure (§93–§104) and shows the symptoms the Owner describes: two parallel title systems, missing top-bar affordances that are documented but not built (unread badge, presence chip), three different card languages, stale permission displays, a dead-end WIP screen reachable from a live notification, and a set of half-wired subsystems (EventBannerBus, SessionNotifier, dead components).

The redesign mission is therefore **not** a rewrite: it is (a) a single coherent design language applied across the existing component library, (b) closing the ~40 concrete UX defects enumerated in §5, (c) finishing the half-wired pieces or honestly removing them, (d) a structured shell (top bar with live status + unread badge, consistent nested headers), and (e) preserving §8's never-break contracts byte-for-byte.

**Severity snapshot:**

| Area | Verdict |
|---|---|
| Firestore rules & data model | Strong — 2 real findings (§7.1, §7.3), rest hardened |
| WebRTC engine | Strong core, honest helper-side LIVE; recipient LIVE not frame-gated |
| Session consent machine | Correct + rules-mirrored; missing JVM tests |
| Pairing protocol | Layered secret weakened by readable raw token (§7.1) |
| UI shell/navigation | Correct route graph; visual consistency is the weak layer |
| UX for elderly users | ~40 concrete defects (§5) |
| Tests | 89 JVM cases, zero Compose/instrumented tests |
| Localization | bn 100%, 13 locales 45 keys behind, ~15 hardcoded literals in code |

---

## 2. Verified inventory (what exists)

### 2.1 Architecture as-built

- **Single-activity Compose app** (MainActivity + RootShell in AppNav.kt), Material3, Navigation-Compose 2.8.2, one flat NavHost (AppNav.kt:481+), 4-tab bottom bar (Home / Family / Tracking / Settings) + root-level notifications screen pushed over the current tab.
- **No ViewModels except two**: shared `HomeViewModel` (rels + sessions + presence + config prewarm; one listener set for the whole app, §75 quota discipline) and `AddViewModel` (pairing FSM + invitation listener). All other state: singletons and buses (`ScreenShareEngine` flows, `NotificationsLog`, `ThemePrefBus`, `LangPrefBus`, `DeepLinks`).
- **Data layer**: repository objects (no interface layer) — PairingRepo, SessionRepo, LiveLocationRepo, LocationAuthzRepo, PlaceAlertRepo(+Engine), PresenceRepo, ConfigRepo, SignalingRepo, SessionPush, AskNotifier, SessionNotifier, NotificationsLog, ServerClock, DeviceId, CrashJournal.
- **Services**: ScreenShareService (mediaProjection FGS), LocationShareService (location FGS), AssistService (AccessibilityService gesture injector), PushTokenService (FCM).
- **Platform**: minSdk 26 / target 34, Compose BOM 2024.09.03, Kotlin 2.0.20, AGP 8.5.2, R8 minify on, release signed in CI from secrets, ABI armeabi-v7a + arm64-v8a. zxing + ML Kit + CameraX for QR; osmdroid 6.1.18 present.
- **CI**: android-build.yml (main pushes): `testReleaseUnitTest` + assembleDebug/Release + APK AXML/signature verify + artifacts. android-pr-checks.yml: testDebug + assembleDebug. kill-push.yml: manual only (crons removed by quota directive). **No lint step anywhere.**
- **Backend**: Firebase Auth (Google Credential Manager + email/password), Firestore, FCM data-only messages, Cloudflare Worker (`/notify` on ask/answer with ID-token auth + claim-before-send; `/sweep` manual; `/health`). Worker secrets (SA JSON, KILL_TOKEN) live in Worker runtime only — APK embeds none (CI-verified build config; google-services.json holds only public client config).

### 2.2 Feature-by-feature status

| Feature | Status | Evidence |
|---|---|---|
| Google + email auth, sign-out cleanup | Working (CI builds; flows read at AuthGate.kt) | AuthGate.kt 480 lines |
| Pairing: family + guest, QR show/scan + manual code | Working; 5-min expiry; FSM in AddViewModel | PairingRepo.kt:282–529 |
| Relationships: create/revoke/guest-expiry/re-activate | Working, rules-mirrored | rules:260–362 |
| Sessions: ask/allow/deny/cancel/expire/end, both-direction family asks | Working; ServerClock-based staleness | SessionRepo.kt, SessionModel.kt |
| Screen share (recipient MediaProjection → helper viewer) | Working engine + wired UI since v0.52 | ScreenShareEngine.kt (2336 lines) |
| Remote control (tap/swipe/long/text/back/home/recents) | Working over data channel + Firestore fallback | engine :1450–1603, AssistService |
| 5-window sequential permission flow (immersive) | Working | SessionFlowScreen.kt |
| Live location share (once/temporary/until-stop/with-history) | Working; scope machine in LocationAuthzRepo | LocationShareService.kt 851 lines |
| Location history + retention (H24/D7/D30) + journey/Movement | Working; bounded day queries ≤1000 | LiveLocationRepo.kt:562–594 |
| Place alerts (arrive/depart, cooldown) | Working rules + engine + JVM tests | PlaceAlertEngine(Test) |
| Tracking tab (own sharing + partner list + detail) | Working; **no map rendered** (NAVIGATION_MAP drift) | TrackingTab.kt |
| Notification center (persisted log, filters, mark-read) | Working | NotificationsScreen.kt + NotifCenterTest |
| FCM ask/answer pushes with shade Allow/Deny actions | Working via Worker /notify | AskNotifier.kt:306–380 |
| Kill-push backstop | Dormant by design (manual dispatch) | kill-push.yml |
| 15 locales, bn default | Working; 13 locales 45 keys behind base | values-*/strings.xml counts |
| Permission wizard (4-step first-open checklist) | Working | PermissionWizard.kt |

---

## 3. Partially implemented / half-wired (must be finished or honestly removed)

1. **`SessionNotifier.start()` has zero call sites** — the "app alive in background" ask-notifier is dead code; killed-app FCM is the only ask path. If `config/notify` is unset, a backgrounded recipient gets nothing.
2. **`NotificationsLog.recordSessionTransitions/recordRelationshipTransitions/recordGuestExpiryWarnings` — no call sites**; the notification center's richest event types never fire from local transitions.
3. **`EventBannerBus` is written (NotificationsLog.kt:394–399) but never collected** — the in-app banner is half-wired.
4. **Bell unread badge + presence chip: specified in NAVIGATION_MAP §2, functions exist (`notifUnreadCount()`), UI never renders them.**
5. **`tracking/places` + `tracking/{relId}/history` are WipTab placeholders** — yet `place_alert` notifications route into `tracking/places` (NotifCenter.kt:137) → a live notification lands on "coming in a future update". Dead-end from a real event.
6. **Dead components**: `QuickActionTile` (Buttons.kt:157) and `PermissionDeniedPanel` (States.kt:190) unused.
7. **`add/progress` hardcodes kind=FAMILY** (AppNav.kt:603) — deep-linked guest invitations show the family flow.
8. **45-key localization lag** in 13 non-bn locales; ~15 hardcoded separator/emoji literals in Kotlin (§5.8 list).
9. **`LocalWebChromeClient`-era drift**: AssistService KDoc says canRetrieveWindowContent=FALSE while config sets it true (needed for typing; code never reads node text) — doc drift to fix in redesign copy.

---

## 4. Duplication and poor organization (refactor map)

1. **Two title systems**: global TopAppBar always shows `app_name` (AppNav.kt:280) while every nested screen also draws its own in-content `BackTitleRow` (Cards.kt:352) and tab roots draw large in-content titles — three approaches; TrackingTab has none.
2. **Transition lambdas duplicated 8×** inline in AppNav (crossfade 150 ms / slide 200 ms copy-pasted per destination).
3. **Card language split**: `SectionCard`/`AppListTile`/`SettingsTile` library vs TrackingTab's raw material3 `Card`+`clickable` rows; PairingChooser's private `AddFeatureCard`; three hand-rolled radio-row variants in Settings.
4. **End-session BigButton block copy-pasted 3×** in SessionScreens.kt:362–409.
5. **`remember { readPerms() }` staleness**: SettingsTab.kt:94 and TrackingTab.kt:79 never refresh on ON_RESUME (HomeTab does it correctly at :119–128) — returning from system settings shows stale permission states.
6. **Consent surface duplicated**: session detail's REQUESTED Allow/Deny duplicates flow window 1 (deliberate §104 fix — keep both, but unify the visual block into one component).
7. `Spacer(Modifier.heightIn(min=8.dp))` misuse (SettingsTab.kt:109/206).

---

## 5. UX defects for the redesign backlog (the Owner's "গোছানো নেই" list)

**Shell**
- 5.1 No unread badge on bell; no online/offline presence chip (both specified, both missing).
- 5.2 Per-screen top-bar titles absent — nested screens rely on in-content headers below a global app-name bar.
- 5.3 `notifications` pushes over tabs with no back affordance distinct from nested pages (back-stack behavior differs).

**Home**
- 5.4 Status-grid tiles route to 4 different destinations with implicit hierarchy; family tile label (`devices_title`) ≠ tab name (`nav_family`).
- 5.5 Double error surfaces possible (ui.error mid-list + ErrorPanel fallback, HomeTab.kt:179–184).
- 5.6 Hardcoded `", "` greeting glue, `"⏳ "`/`" · "` literals (:169, :334, :800) — grammar breaks in bn/RTL.

**Family / member detail**
- 5.7 Past (unusable) rows open the same detail that then reports "not found" — needs re-pair affordance instead.
- 5.8 Nickname save: cramped BigButton-in-Row; "saved" feedback is auto-clearing tertiary text (FamilyScreens.kt:318–345).
- 5.9 Disabled danger rows look nearly identical to enabled (only missing chevron).

**Pairing**
- 5.10 QR plate hardcodes Color.Black-on-white, bypassing theme tokens (PairScreen.kt:274/290).
- 5.11 ScanScreen role-preview dialog overflows: 7 text blocks + BigButton inside AlertDialog's confirm slot (ScanScreen.kt:235–258).
- 5.12 Add-tab-era duplicated CTA (empty state + bottom button both push `add`).

**Tracking**
- 5.13 No map at all (osmdroid is a dependency but unused) — partner list rows only; NAVIGATION_MAP promises otherwise.
- 5.14 watchError renders dead-end raw text, no retry (TrackingDetailScreen.kt).
- 5.15 Place-alert notifications → WipTab placeholder (see §3.5).

**Session viewer / flow**
- 5.16 Recipient declares LIVE on pc-CONNECTED without frame evidence (engine :1188) — violates "never fake LIVE" for the recipient side; helper side is properly frame-gated.
- 5.17 Diag log tail (last 6 lines, monospace, no collapse) is developer-grade UI shown to elders.
- 5.18 LIVE window stacks 10 blocks; Stop-sharing and End-session adjacent at bottom (mis-tap risk).
- 5.19 SelfPreview fixed 160dp height — the only fixed-height offender for font scaling.
- 5.20 Nav-injection row: 3 raw OutlinedButtons across, no maxLines guard for Bengali labels.
- 5.21 Flow ✕ contentDescription reuses "Cancel" semantics (SessionFlowScreen.kt:315).

**Notifications**
- 5.22 Mark-read button labeled "OK" (cmn_ok, NotificationsScreen.kt:249).
- 5.23 Unread indicator = 8dp color-only dot (no text alternative; WCAG/owner rule: never color alone).
- 5.24 Filter chips horizontally scrolled — post-"Security" chips hidden; ~32dp height < 48dp touch target.
- 5.25 Unknown event types render raw `event.type` as label (:303).

**Settings**
- 5.26 Two near-identical tiles ("set_dev_entry_t" vs "set_devices_title") both leaving Settings.
- 5.27 Stale permission read (no ON_RESUME refresh) — returning from system settings lies.
- 5.28 Localization: 45 keys missing in 13 locales; base strings.xml:16 comment still says "default = English" while Lang.kt:42 defaults bn.

**Accessibility**
- 5.29 All critical findings consolidated in §7-A11y list of the UI audit: mark-read label, color-only dot, <48dp chips, mislabeled ✕, icon-only risks in nav-injection row.

---

## 6. Complexity to remove (with the safe boundary)

| Complexity | Disposition in redesign |
|---|---|
| Two title systems | One top bar with per-screen title slot; in-content duplicates removed |
| 8× duplicated transition lambdas | One `nestedEnter/exit` pair applied via wrapper |
| Raw Card rows in TrackingTab | Migrate to AppListTile/SectionCard library |
| Dead QuickActionTile/PermissionDeniedPanel | Remove (verified unused) |
| EventBannerBus half-wired | Wire: collect in RootShell as one banner surface (fills G1's in-app gap) |
| SessionNotifier dead code | Wire start()/stop() to foreground lifecycle OR delete; decision must come with quota note (1 doc listener) |
| CrashJournal/diag tails on screen | Collapse behind "technical details" expander (per master prompt §10) |
| `add` route root + chooser | Keep chooser as the only entry (already done §104); retire remaining `add` root if redundant |

---

## 7. Security & privacy findings (ranked)

1. **Pairing invitation raw token readable**: `pairingInvitations` `allow get: signedIn()` (rules:153) while the doc stores the raw 20-hex `token` (PairingRepo.kt:322). Layered secret collapses to the 59.5-bit doc id. Fix direction: move token out of get-visible fields (hash-only doc + token delivered out-of-band via QR only) — but **any rules change requires the rules-probe battery re-run; do not weaken redemption checks** (rules:212–218 verify claimToken server-side).
2. **Legacy liveLocations read path**: an ACTIVE relationship + `sharingEnabled==true` allows counterpart reads with **no** locationAuthorization (rules:681) — per-recipient revocation does not cut this path. Fix direction: tighten to also require authorization doc for non-owner reads; needs migration check for existing sharing sessions.
3. **TURN credentials readable by any signed-in user** (config get: signedIn, rules:661–665). Acceptable only while TURN creds are temporary; revisit with provider decision.
4. **REQUESTED→EXPIRED writable by either participant with no server deadline check** (rules:573–576) — either side can kill a live ask early. Low impact (deadline 4 min); fix in a rules wave with probes.
5. **No rate limits possible in rules** — ask-spam by a paired helper triggers Worker /notify (≤3 FCM/doc, claim-idempotent per doc). Client-side pacing already exists (open-session guard); document as accepted risk.
6. **KILL_TOKEN is a shared bearer** (sweep auth) — leak ⇒ sweep DoS; acceptable for manual-only dispatch.
7. APK embeds no secrets (CI build config + manifest + proguard verified; google-services.json = public client config only; Web Client ID injected via BuildConfig env).
8. Privacy positives verified: notifications/log carry names only (no coordinates); crash journal local-only, capped; diag logs record text length + percent coordinates only; `allowBackup=false`; no background location permission; assist typing replaces (never reads) field content.

**Do-not-touch security invariants** (master prompt §12 mapped to code):
- Consent per session (rules:546–559 grant=recipient within deadline; deny=recipient; cancel=helper) — mirrored in SessionRepo transactions.
- Pairing grants no session access; guest expiry ≤3 h server-side (rules:301–312, 342–352).
- Revocation terminal (`revokedAt` — rules:778–805).
- Remote commands only within ACTIVE session, epoch+freshness gated (engine :279–284, :1306–1417), flood cap 25/s, payload caps.
- Worker re-reads session doc; never trusts caller claim (worker :736–766).

---

## 8. NEVER-BREAK contracts (redesign must preserve byte-for-byte)

1. **Deep-link route strings consumed by live code**: `home/session-flow/{id}`, `home/sessions/{id}`, `tracking`, `family`, `family/{relId}`, `tracking/places` (NotifCenter.kt:128–148 map + AskNotifier/LocationShareService/PlaceAlertRepo call sites) via `frs.route` extra bus (AskNotifier.kt:49–67). Renames need migration + NotifCenterTest update together.
2. **Never a dead end**: unresolvable route → Home fallback (AppNav.kt:170–177, 415–418).
3. **Lit tab tells the truth**: nested routes switch to owning tab before push (goRoute, AppNav.kt:410–431).
4. **Immersive session-flow contract**: bars hidden, one permission per window, auto-skip granted, exit optional (SessionFlowScreen.kt:94–119).
5. **One shared HomeViewModel listener set** — screens must never open their own rels/sessions listeners (§75 quota).
6. **State honesty**: ServerClock for all deadline math (SessionModel staleness; v0.56 contract); no fabricated states; unknown notif types stay visible unlabeled; WipTab honesty pattern retained for genuinely-unbuilt surfaces.
7. **Firestore field names + doc-id conventions** (full list in data-audit §8): pairKey rel id, 24-hex deviceId, `{recipient}_{owner}_{deviceId}` authz ids, history `{deviceId}_{millis}`, fcmTokens sha24 ids, signal {aud,from,type,payload,ep,createdAt}, liveLocations hasOnly set incl. merge-delete sentinel, locationAuthorizations flattened flags + revokedAt terminal.
8. **Locale machinery**: bn fresh-install default, 15 locales, `LangPrefBus.wrap` attachBaseContext, digits via DecimalFormatSymbols, all user-visible text via stringResource.
9. **CI gates**: release tests + APK verify must stay green; kill-push remains manual-only (quota directive); do not re-enable crons.
10. **rules parity rule**: any firestore.rules edit ships with the probe battery re-run and a rules-version note in worklog; rules remain the final authority — never client-side-only.

---

## 9. Quota & performance watchlist

- `watchRelationships` is the only uncapped listener (no `.limit()`) — add `.limit(50)` safety in a data-wave (harmless at family scale).
- SessionFlow's 1.2 s ON_RESUME poll — bounded, keep but document.
- History delete-all enumerates in 200-doc batches (D30 can be thousands of reads) — acceptable for explicit user action; show progress copy.
- WebRTC setup on main thread (engine :143) — jank risk on low-end phones; move to dedicated executor in a later engine wave (NOT in UI redesign scope; risk accepted).
- 30-s location cadence worst case ≈2,880 writes/day — existing gates (25 m movement, back-off) keep this bounded; do not regress.

---

## 10. Redesign plan (binding scope per phase)

- **PHASE 1 — Design language**: Material3 token system on the existing Theme.kt (keep emerald→ refine toward specified sky/deep-blue primary, teal secondary, warm-yellow accent, warm off-white bg, white cards); light+dark; typography scale (keep SeniorTypography one-step-larger, verify bn rendering); spacing/shape/elevation ladders (extend existing 8/10/16/20/22); button/card/badge hierarchies formalized as component APIs; status-badge system extended (LIVE/STALE/OFFLINE/EXPIRED + unread).
- **PHASE 2 — Shell**: one TopAppBar (app logo+name left; presence chip; bell + unread badge right; per-screen title slot for nested routes), 4-tab bottom bar retained, centralized transitions, back-title row retired in favor of top-bar titles, `notifications` gets explicit back behavior; fix add/progress kind pass-through; wire EventBannerBus banner; keep all §8 contracts.
- **PHASE 3 — Component completion**: finish/extend Cards/Buttons/Badges/States (add AppChip ≥48dp, Banner, ProgressBlock, RetryPanel, SecureQrPlate theme-aware); remove dead components; unify radio rows; typography pass for 1.3× font scale; a11y label fixes (mark-read, ✕, unread dot text alternative).
- **PHASE 4 — Core screens**: Home (greeting+glue string, one error surface, hero consent card retained, status grid → labeled destinations, recent activity); Family (member card spec: avatar/model/presence/last-seen/kind badge/guest countdown; detail: connection, actions incl. re-pair for past rels, nickname inline save UX); Pairing (guided steps: chooser → create/scan → progress → success/expired/cancelled/error; theme-safe QR; dialog redesign); Settings (5 categories per master prompt, ON_RESUME perms refresh, dedupe device tiles, destructive confirmations retained).
- **PHASE 5 — Advanced screens**: SessionViewer (state ladder: Connecting/Waiting-consent/Connected/no-video/Reconnecting/Failed/Expired/Ended; frame-gated LIVE both sides via engine frameStats — recipient fix is an engine-truth change requiring careful probe; diag behind expander; control dock redesign with End always visible); Tracking (map via existing osmdroid dep on tab root + freshness layers; detail retry; places/history: build minimal real surfaces to kill the WipTab dead-end OR reroute notifications honestly); Notifications (48dp chips, wrapped filter row, mark-read label, unread text badge).
- **PHASE 6 — Integration verify**: every UI action traced to real repo calls; permissions checklist; deep-link matrix test; rules untouched unless §7.1/§7.2 wave separately authorized (NOT bundled silently into UI phases).
- **PHASE 7 — QA**: static gates extended to new files; all existing 89 JVM tests green; new JVM tests where pure logic added (route map, badge counts); CI green on feature branch; visual check via rendered screenshots of each screen (light/dark, bn/en, 1.3× font) — recorded as images in this repo's docs.
- **PHASE 8 — Release readiness**: change report, known limitations (physical two-device session matrix remains Owner-manual — honest), APK artifacts via existing CI, no auto-merge to main.

**Out of scope for this redesign (explicitly):** firestore.rules §7.1/7.2/7.4 tightening (separate security wave with probe battery + rules publish ritual), main-thread WebRTC executor migration, TURN provider decision, bn-vs-en default flip (Owner decision recorded both ways in worklog — keep bn, ask Owner separately).

---

## 11. Test coverage as-found (baseline for gates)

- 89 JVM cases in 5 files (Movement 25, PlaceAlert 20, NotifCenter 25 incl. route-string guard, DeviceId 6, SessionStale 13) — all run in CI on release path (CI).
- Zero Compose UI tests, zero instrumented tests. Physical-device matrix = Owner manual checklist (documented in worklog) — NOT claimed as done.
- Rules verified historically by 5 Node probe suites (manual runs against production; see scripts/).
- **Redesign adds**: navigation-route unit guard already exists (NotifCenterTest) — extend for any new routes; JVM tests for any new pure logic; visual screenshot review per Phase 7; no test claims without execution evidence.

---

*Audit compiled by the redesign agent, 2026-11-27, from complete source read. Corrections and drift findings are tracked in the worklog under the redesign wave entries.*
