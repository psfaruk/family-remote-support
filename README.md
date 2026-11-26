# Family Remote Support

Android-to-Android remote support app for families.
A trusted family member helps fix another family phone — always with the receiver's clear permission.

## Status

- **🟢 RELEASE-READY — v0.57.0 (versionCode 79) — Family-tab গোছ-করণ ওয়েভ (worklog
  §104):** the second tab is FAMILY now (nav_family ×15 locales, Icons.Person) — the
  connected-family list is the TAB ROOT (route `family`, ui/family/FamilyTab.kt,
  rendered from the ONE shared HomeViewModel listener set), the member detail moved to
  `family/{relId}`, and pairing is a NESTED chooser (route `add`, ui/add/
  PairingChooserScreen.kt) behind the list's "Add a new phone" button — the old
  seven-section "Add Device" tab root is gone. `home/family` + `home/family/{relId}`
  removed (one thing, one place); NotifCenter's pairing/relationship/presence rows route
  to `family`/`family/{relId}`; goRoute cross-tab leak closed (switch to the OWNING tab,
  then push). Previous:
- **🟢 RELEASE-READY — v0.51.0 (versionCode 71), 2026-11-02 — W3 pairing-subtree
  wave (worklog §94):** the REAL home subtree lands behind the auth gate —
  wave 2 of the documented 8-wave plan (docs/FRONTEND_UI_PLAN_BN.md) on top
  of W1's reconstructed shell. AuthGate (Google Credential Manager bottom
  sheet + email/password sign-in/create/reset, every failure localized);
  ONE shared HomeViewModel — the whole subtree reads a single listener set
  (open sessions as helper+recipient, relationships as helper+recipient, one
  presence doc per live link), swapped deterministically on sign-in/out;
  HomeTab dashboard (the incoming ask is the consent hero, live/awaiting
  countdown cards against ServerClock, 2×2 status grid with 30 s-isolated
  security tick, quick actions, top-3 linked phones with presence, open +
  just-ended session activity); family list + member detail (local-only
  nicknames, ask-session, revoke/remove behind confirmation dialogs);
  sessions list + session detail (facts, deadlines, ended-by — cold deep
  links filled by a one-shot read); the shell owns the foreground-only
  presence ticker (heartbeat on entry + every 5 min while RESUMED + a
  NonCancellable final beat) and the one-shot FCM registration. 64 new
  strings ×15 locales — full translations, no fallback shortcuts.
  Previous: **v0.49.0 (69) — W1 frontend-rebuild wave (worklog §93):**
  the never-committed frontend reconstructed and finally
  committed — main's CI had been red since run #867 because nine backend files
  import `ui.LangPrefBus` / `ui.nav.AppRoutes` / `MainActivity`, classes no branch
  ever contained. Wave 1: full emerald Theme.kt (§92 tokens,
  SeniorTypography, shape ladder), LangPrefBus (bn default), AppRoutes + RootShell
  on Navigation-Compose (4 tabs, bell, crossfade 150 ms / nested slide 200 ms,
  saveState/restoreState, DeepLinks cold-start + onNewIntent, never-dead-end
  routing), States.kt design-system (EmptyState/LoadingSkeleton/ErrorPanel/
  PermissionDeniedPanel), stableDeviceId() (ANDROID_ID), slim MainActivity host,
  `ph_wip` ×15 honest placeholders. Gate green (CI-identical toolchain): 70/70
  unit tests, assembleDebug, assembleRelease+R8+lintVital. Waves W3–W8
  (Pairing, Consent+Viewer, Tracking, Settings, NotifCenter,
  Places+History) follow.
  Previous: **v0.48.0 (68), 2026-11-02 — design-detail wave (worklog §92):**
  Owner-directed identity rebrand blue → **emerald** (Theme.kt's two
  full M3 schemes swapped literal-for-literal; amber family-accent and rose error kept;
  tertiary → teal so success-chips stay distinct from emerald info-chips; heals the old
  launcher-was-green-but-theme-was-blue mismatch), the auth hero shield recolored,
  SettingsTile/SectionCard leading icons moved into tonal primaryContainer circles,
  EmptyState's fallback icon rests on a soft surfaceVariant circle, and the Home hero
  greeting became time-aware (`greet_morning/afternoon/evening/night` — full ×15
  locales; `home_welcome` retired). Zero behavioral change, zero new permissions, zero
  Firestore traffic.
  Previous-2: **v0.47.0 (67), 2026-11-01 — audit-fix wave 2 +
  build-rescue wave (worklog §90–91):** notification event-matrix filled (pairing /
  revoke / guest-expiry / permission-lost / presence events now reach the Notification
  Center AND an in-app banner), session-pipeline bug fixes B1–B4 (ServerClock tray
  timeout, bounded goAsync, push retry worker, background ask sweep), nicknames
  everywhere, Settings "Dead-app alerts" status row, Bangla first-run default.
  Build fixes after CI #864: `privacy_body` apostrophe escapes (AGP 8.5.2's Kotlin
  aaptcompiler misreports them as "Invalid unicode escape `{str}`"), duplicate
  companion object, duplicate imports, `notifyBlocking` qualifier. Local CI-identical
  gate: **70/70 unit tests, debug + release APKs green** (Temurin 17 + Gradle 8.9 +
  SDK 34). All master-plan milestones **M0–M10 ✅** + the Owner's Pre-M10 polish pass.
  The final report lives in **`docs/RELEASE_NOTES.md`** (features, install,
  build-from-source, known-limits ledger, maintenance runbook, milestone ledger).
  Earlier milestones this README had not yet recorded:
  - **M6 ✅ (docs-only, v0.33.0/52):** Family/Guest authorization verified live — full
    probe battery 4/4 green (pairing round-trip + claim fences; session-FSM audit
    A0–A21; negative P0–N18 + G1/G2 guest-window/kind fences; liveLocations 12/12),
    synthetic fixtures self-cleaned. Worklog §69.
  - **M7 ✅ (docs-only, v0.33.0/52):** 2-agent remote-support integration audit —
    WebRTC/session/signaling + assist/FCM/kill-push chains all intact, zero refactor
    regressions; 3 honest findings recorded (stale sandbox sweep copy re-synced;
    CLOUDFLARE_SETUP "app-side instant call shipped v0.19.0" claim retracted — never
    implemented; Worker secret still false = Owner-blocked then). Worklog §70.
  - **M8 ✅ (v0.34.0/53 — code):** notifications LOCAL persisted events store (G2:
    filesDir JSON, cap 100, zero extra Firestore reads, cleared at sign-out) +
    accessibility labels + i18n completion (default↔bn inversion fixed — 209 swaps;
    526 keys × 15 locales, per-locale verification matrices PASS) + per-second
    recomposition isolated (TickingBlock). Worklog §71.
  - **M9 ✅ (docs-only, v0.34.0/53):** TEST_PLAN execution — every AUTO row re-run
    live 4/4 green; security review (full 615-commit history scan: zero secrets;
    workflows least-privilege; manifest posture re-checked); Firebase verified
    end-to-end (Firestore REST read 200 → FCM send 200 + message_id to the live
    phone); quota budget documented (TEST_PLAN §1a). Worklog §72.
  - **Pre-M10 ✅ (v0.35.0/54 — code, current release):** Owner polish pass — Settings
    re-partitioned into five cards top-to-bottom (Account → Device Management →
    Privacy & Security → Preferences → About & session, red-outlined sign-out last),
    Language became ONE row opening a capped+scrollable 15-language picker dialog,
    bell→Settings "content dropped below" root-caused and fixed (top-level tabs now
    enter at top), keyboard/IME ride-up fixed (`adjustResize` + ime inset padding),
    signed-out Family blank screen fixed, large-font tile titles 2-line. Worklog §73.
  - **M10 ✅ (docs-only, APK unchanged v0.35.0/54):** release-readiness closed —
    `docs/RELEASE_NOTES.md` added; **the last open infra item resolved:** the Owner
    unlocked the Cloudflare API token (allow-all edit) → `FIREBASE_SA_JSON` set as a
    runtime Secret via the REST secrets API (HTTP 201) → `/health` `true` → cron
    proven firing every minute with 2 subrequests per sweep (OAuth + Firestore) —
    **all three kill-push tiers simultaneously operational for the first time.**
    Worklog §74.
  - **Post-M10 ops change ✅ (v0.36.0/55 — current release): Owner quota directive
    ("read/write only when the user acts; auto-updates off; zero requests from the
    sandbox, only from the app").** Root cause of the recurring evening
    RESOURCE_EXHAUSTED: the sandbox kill-push service was polling Firestore every
    5 s **as two zombie instances** (≈69k read attempts/day = >100% of the free
    50k/day quota by itself), plus the Worker's every-minute cron (2,880/day) and
    the Actions 5-min backstop (576/day). Resolution — every auto poller parked:
    sandbox service killed (zero sandbox→Firebase traffic), Worker cron removed
    (`wrangler.toml` `crons = []`, verified `schedules: []`; Worker kept as
    on-demand `POST /sweep`), Actions schedule disabled (dispatch-only). App-side
    audit (independent agent) proved ZERO timer-driven reads in the app; the one
    timer-driven write with the app closed (15-min presence `HeartbeatWorker`) was
    retired — **presence is foreground-only now** (open + every 5 min while RESUMED
    + final write on ON_STOP; old installs' persisted work self-terminates and is
    cancelled at first v0.36.0 open), SessionNotifier got a `.limit(10)` cap.
    **Net: both phones' apps closed → project Firestore traffic = exactly zero.**
    Honest trade-off + 30-second re-arm runbook: RELEASE_NOTES §9a +
    CLOUDFLARE_SETUP (কোটা-নির্দেশ). Worklog §75.
  - **QA & dedupe wave ✅ (v0.37.0/56 — code, current release): Owner's full
    back-end test order ("test login/logout latency, every feature, crash,
    family/guest add + revoke→reconnect, screen-share quality/latency, map zoom,
    roadmap/sitemap, dedupe duplicate functions, verify secrets, delete dead code
    & sandbox data, refresh preview").** Six parallel deep audits (auth, pairing/
    revoke, screen-share engine, map/tracking, navigation/duplicates, crash-risk)
    + secrets scan + VLM screenshot verification. Results: revoke→family reconnect
    works by design (fresh code required — single-use invitations); touch control
    rides the WebRTC data channel (~50–150 ms) with Firestore fallback; zoom works
    and never fights live updates; 429 windows degrade honestly (no crash, no retry
    storm). Fixes shipped: **2 edge-crash paths closed** (LocationShareService
    no-permission startForeground 5-s contract → type-0 fallback; unguarded
    createPeer() in helperRestartRound), **latency** (TURN+quality config fetches
    parallel on both roles ≈10 s faster time-to-first-frame; the 3 registration
    writes now concurrent; every auth call timeout-bounded at 20 s), **auth
    hardening** (AuthStateListener wires server-side sign-out/revocation into the
    UI; CancellationException rethrow convention completed; signed-out blank
    `home/family/{relId}` fixed), **14 of 15 duplicate clusters single-sourced**
    (answerSession ×3 → SessionActions.kt; relationship watcher ×3 →
    rememberRelationshipWatch; 30 s/10 s clock loops ×7 → TickingBlock
    intervalMillis; BackTitleRow ×3 → Core.kt; endedBy ×2 → Badges.kt;
    friendlyError now delegates Firestore mapping to describeFirestoreError; the
    Add tab's duplicate watchSessions listener removed — it consumes the root
    SessionWatchViewModel state; POST_NOTIFICATIONS ×5 → isNotifGranted;
    fine/coarse ×3 → hasAnyLocationPermission; trackable-counterpart predicate ×2;
    PresenceBadge/Chip share rememberPresenceState; chevron ×8 → SettingsChevron;
    radio rows unified; redundant sharing-pref writes removed), dead
    cancelNotification deleted, sandbox stripped of 315+ MB stale data and the
    kill-push service folder removed (can never auto-start again). Worklog §76.
  - **Owner's remaining actions are device-side only:** reinstall both phones on
    v0.37.0/56 and run the device checklists (TEST_PLAN device rows + §71/§73 quick
    regressions). Everything automatable is verified green.

- **Phase 18.1–18.8 ✅ (v0.22.0→v0.26.0, versionCode 41→45) — DEEP-AUDIT SERIES, 8 rounds:**
  Owner-ordered audit chain: pairing/session lifecycle + reboot-reconnect hardening (18.1, v0.22.0/41),
  fullscreen session-bar UX fix (18.2, v0.23.0/42), streaming touch-latency fix (18.3, v0.24.0/43),
  notification-chain E2E + latent Firestore precondition bug fixed (18.4, infra), server-side rules
  hardening + 23-case live probe (18.5, infra), Android app-logic/state audit + pairing-code widening
  6→12 digits (18.6, v0.25.0/44), UI/i18n audit — notification localization + privacy/rules text in
  13 more languages, 15-language system complete (18.7, v0.26.0/45), security/privacy audit —
  free-text size-caps on remaining rules paths + secrets/manifest/logging/worker sweep clean
  (18.8, infra). Full records in `worklog.md` §55–§59.

- **Phase 19 + 20 ✅ (v0.27.0→v0.29.0, versionCode 46→48) — FULL i18n + QUOTA RESILIENCE:**
  Phase 19: the ~305 hardcoded Bengali UI strings are fully extracted into the 15-language
  system — QrScanner + PermissionWizard (19.1, v0.27.0/46), then MainActivity + the error
  pipeline with 231 keys × 15 locales, Compose-context-safe stringResource (19.2, v0.28.0/47);
  `worklog.md` §61–§62. Phase 20 fixes the Owner's live "Firestore error RESOURCE_EXHAUSTED"
  screens (Firestore free tier = 50,000 reads/day): the sandbox kill-push tier polled every
  5 s — 2 queries × 17,280 sweeps/day ≈ 69% of the whole quota; it now polls every 30 s with
  quota-aware backoff (≈ 11.5%), the shared sweep EXPIRES deadline-less zombie REQUESTED docs
  instead of re-reading them forever, RESOURCE_EXHAUSTED now shows an honest localized message
  (err_quota × 15 locales) instead of a raw English dump, and the presence badge/chip labels
  are localized too. **Current build: v0.33.0 (versionCode 52)** — full records in
  `worklog.md` §63.

- **Phase 21 / M1 ✅ (docs only, APK unchanged v0.29.0/48):** full repository audit by 3 parallel
  agents + 9-doc planning set in `docs/` (PROJECT_CONTEXT, FRONTEND_ARCHITECTURE, NAVIGATION_MAP,
  LIVE_LOCATION_ARCHITECTURE, FAMILY_GUEST_AUTHORIZATION, ANDROID_PERMISSION_MATRIX, TEST_PLAN,
  IMPLEMENTATION_STATUS + UI_UX §26 reconciliation). Live location graduates from placeholder to
  a consent-based, quota-bounded Firestore design at M5.
- **Phase 22 / M5 ✅ (v0.33.0, versionCode 52) — LIVE LOCATION (Owner's "M5" command):**
  The Tracking tab is real now — consent-based family location sharing exactly per
  `docs/LIVE_LOCATION_ARCHITECTURE.md`: osmdroid OSM map (Apache-2.0, mandatory on-map
  attribution, app User-Agent per OSMF tile policy) with one marker per authorized
  counterpart, LIVE/STALE/OFFLINE freshness (an old coordinate is NEVER labeled live;
  "Last known — HH:MM ±N m" always visible), device selector sheet, consent sheet →
  runtime FINE/COARSE grant → location-type FGS with a persistent coordinate-free
  notification (stop is one tap, in three places: notification / Tracking / Settings).
  Engine: FusedLocation with LocationManager fallback, Δt/Δd/accuracy gates (≥interval,
  ≥25 m, ≤100 m), stationary back-off ×2→5 min, update-in-place single doc
  `liveLocations/{uid}_{devId}` — never a history (deleted on stop/sign-out; the sweeps
  can never touch the collection). Rules: counterpart-of-ACTIVE-relationship only (guest
  window honored) + sharingEnabled + field/range/±5-min-freshness enforcement —
  **probe-verified live: 12/12 cases** (deny stranger / sharing-off / revoked /
  post-window-guest / forged-fields / out-of-range / stale-timestamp / impersonated-write /
  list; allow ACTIVE counterpart + live guest). `tracking/{relId}` Location Details route
  (read-only counterpart status + open-in-maps). Settings Location partition made real
  (toggle + 30 s/1 min/5 min interval). 2 real parallel agents (M5-A engine / M5-C map UI)
  + coordinator surgery; i18n +32 keys × 15 locales. Full record in `worklog.md` §68.

- **Phase 21 / M2 ✅ (v0.30.0, versionCode 49) — SHARED APPLICATION SHELL (Owner approved the M1
  doc set with the "M2 শুরু করো" command):**
  • Decision C3 spike ADOPTED — the shell now runs on **Navigation-Compose 2.8.2**: 4 tab
    destinations + a `notifications` route, `saveState/restoreState` tab switching, crossfade
    ≤150 ms; routes + top/bottom bars extracted to `ui/nav/AppNav.kt` (AppRoutes/goTab/AppTopBar/
    AppBottomNav). Overlays (wizard, pair sheet, consent modal, fullscreen session) keep their
    exact composition sites — cold-start-from-notification / wizard / fullscreen behavior
    unchanged by construction (W1 gate; device confirmation = Owner, TEST_PLAN #7/#8/#24).
  • **C1 tab rename shipped in all 15 languages:** Home · **Add Device** (icon PersonAdd) ·
    **Tracking** · Settings — plus the tab-name fixed inside 7 copy strings per locale that
    pointed users to the old "Phone" tab.
  • **Dedicated notifications surface** (`ui/notifications/NotificationsScreen.kt`): the bell now
    opens REAL events only — pending consent ask, permission-checklist gaps, failed setup steps,
    live sessions — all derived from data the app already listens to (zero extra Firestore
    reads); in-memory only, no fabricated history (persisted events store = M8 decision).
  • Design-system start: SectionCard/AppListTile/EmptyState/WideOutlinedButton promoted VERBATIM
    to `ui/components/Core.kt`; header title now the localized brand `app_title`
    ("Remote Family Support") — closes the hardcoded-top-bar-title audit finding.
  • Honest notes: back from a non-start tab now returns Home before exiting (platform-standard
    tab behavior — documented delta); pre-existing default↔bn locale inversion of ~203 legacy
    keys DISCOVERED and recorded (fix = M4/M8 i18n wave, untouched here).

- **Phase 21 / M3 ✅ (v0.31.0, versionCode 50) — FRONTEND REDESIGN: SCREEN EXTRACTION + VIEWMODEL
  LAYER + COMPONENT LIBRARY COMPLETE (Owner's "M3" command):**
  • **Screen extraction (FRONTEND_ARCHITECTURE §3/§10 W2):** the 4 tab screens + their detail
    composables moved VERBATIM out of the 5,683-line `MainActivity.kt` into their own files —
    `ui/home/HomeTab.kt` (+consent card/dialog, feature tiles), `ui/pairing/AddDeviceTab.kt`
    (PairingCard/PairingSections/role sheet/option rows, 1,760 lines), `ui/settings/SettingsTab.kt`
    (+activity feed, appearance/language rows, assist/notification tiles, dialogs, 1,091 lines),
    `ui/tracking/TrackingTab.kt` (the honest M5 placeholder, renamed). MainActivity slims to
    ~2,000 lines: shell wiring + root session effects + session surfaces only.
  • **ViewModel layer added** (`lifecycle-viewmodel-compose` 2.8.6): `ui/home/SessionWatchViewModel.kt`
    owns the session watch as `StateFlow<SessionsUiState>` — listener failures are now ROUTED
    into the state (closes audit risk #5: the old `onError = { }` swallowed them) and surface on
    Home as a real error panel with retry while no snapshot has arrived; `LoadingSkeleton` shows
    during the first load. Root-scoped ON PURPOSE so the v0.21.0 zombie-sweep/stop-guarantees
    still run on every tab (regression avoided by construction).
  • **Component library complete (FRONTEND_ARCHITECTURE §6):** `ui/components/Cards.kt`
    (SettingsTile/IconStatusTile/QuickActionTile), `Buttons.kt` (BigButton), `Badges.kt`
    (StatusBadge/sessionStatus/sessionBadgeKind/statusChipColors/PresenceBadge/PresenceChip),
    `States.kt` (LoadingSkeleton/ErrorPanel/PermissionDeniedPanel) — all verbatim promotions,
    one variant of each widget app-wide. 2 real parallel extraction agents + coordinator surgery
    (file-ownership rule), static verification passes, CI-gated.
  • Honest notes: the nested detail routes of NAVIGATION_MAP §2 (home/family/{relId},
    home/sessions/{id}, settings/*, add/*, tracking/{relId}) are NOT built in this milestone —
    tab-level redesign + extraction shipped first; route-tree expansion recorded as the next
    wave (M4). Error collection uses `collectAsState` (shell-always-composed scope) — the
    `repeatOnLifecycle` wording of FRONTEND_ARCHITECTURE §4 is satisfied in effect; no extra
    runtime-compose dependency (C4 minimal-deps discipline).

- **Phase 21 / M4 ✅ (v0.32.0, versionCode 51) — NESTED NAVIGATION WAVE 1 + SETTINGS 8
  PARTITIONS + INTEGRATION CHECKS (Owner's "M4" command):**
  • **The Home subtree of NAVIGATION_MAP §2 is real now:** `home/family` (Family Overview —
    the trusted-device list with live presence + guest countdowns), `home/family/{relId}`
    (Member Details — the old paired-phone action bottom-sheet promoted to a route: role,
    guest window, request-session, family revoke, guest remove, all via the SAME
    PairingRepo/SessionRepo calls), `home/sessions` (Recent Activity — open sessions + the
    last-finished line, each row a route link) and `home/sessions/{id}` (Session Details —
    status/type/helper/recipient/duration/ended-by; LIVE while the root watch holds the
    session, otherwise the SAME one-shot `getSession` read the last-finished line already
    performs). Two warm `QuickActionTile` entries on Home lead into the subtree; nested
    routes slide in ≈200 ms and honor the system Animator duration scale (reduced motion =
    instant); the Home tab stays selected on its nested routes (`AppRoutes.tabForRoute`);
    system back pops them (TEST_PLAN #8 now covers REAL nested navigation).
  • **Settings restructured into the master instruction's EIGHT partitions** (Account ·
    Appearance (theme+language) · Device Management · Location & Privacy · Remote Support ·
    Guest Access · Security · About — real features only): the paired-phones entry and the
    Guest Access note point into `home/family`; the devices registry moved from Account into
    Device Management; the honest "live location = coming release, nothing collected today"
    note lives in Location & Privacy; sign-out stays LAST (the Owner's standing Phase-16
    order — recorded deviation). The old Settings Activity section graduated to the
    `home/sessions` route (ActivityTab/ActivityFeed deleted).
  • **add/* flow stays modal ON PURPOSE** (NAVIGATION_MAP §3: QR scanner, role preview and
    permission wizard remain dialogs/sheets so Back dismisses them without leaving the
    flow); `tracking/{relId}` waits for M5. The Add Device tab keeps the pairing flow + the
    relationship listener/guest-expiry sweep only.
  • **Manifest assist-config doc drift FIXED** (the comment claimed
    `canRetrieveWindowContent=false` while the config has been `true` since Phase 8.3 for
    ACTION_SET_TEXT typing — the comment now tells the truth and points at the config).
  • 2 real parallel extraction agents (M4-A family screens / M4-B activity screens, strict
    file ownership) + coordinator surgery; 30 new string keys × 15 locales (450 entries,
    XML-verified); zero new dependencies, zero new Firestore listeners/queries, zero
    rules/database changes. Static verification suite green (459 R.string refs resolve,
    parity, brace balance, deleted-symbol sweep, symbol matrix).

- **Phase 17 ✅ (v0.21.0, versionCode 40) — FULL-CODEBASE AUDIT + FIX ROUND:** Owner-ordered deep
  audit of every phase (4 parallel review agents over app/rules/worker/CI + owner verification of
  the findings) surfaced 30+ real defects; all high/critical ones are fixed in this release.
  App fixes: (1) the tab-scoped "no session → stop everything" effect fired on the EMPTY
  pre-snapshot loading state — tab switches, rotations and language changes KILLED LIVE SHARES;
  it now lives at the root, gated on a loaded flag. (2) The QR-save toast cancelled itself
  mid-IO (self-invalidating LaunchedEffect key — the Owner's "saved but no feedback" complaint);
  replaced by a monotonic trigger. (3) Sign-out now tears down any live share/viewer (the old
  code kept the MediaProjection service CAPTURING under a signed-out account). (4) SdpObserver
  callbacks hopped to the main thread (lost-ICE race → intermittent connection failures).
  (5) "bye"/"watch" signals are freshness-gated and the signal queue is wiped on teardown (a
  stale bye used to instantly kill a fresh re-share). (6) Deferred capture/watch starts carry a
  round token (no more zombie shares or leaked PeerConnections). (7) MediaProjection system-stop
  is routed into the engine and the FGS stops itself on IDLE. (8) cmd replay window accepts
  ±clock skew (phones with manual clocks no longer refuse every Firestore-path tap). (9) English
  now REALLY defaults on non-English devices (the locale wrap skipped EN) and bn→en switching
  resets Locale.getDefault (no more Bengali digits inside the English UI). (10) The pinned
  SessionKeyBar pads above the measured bottom nav (no longer covers the tab icons). (11) FCM
  token registration is independent of device registration and a new PushTokenService re-writes
  the registry on token ROTATION (root cause of "notifications don't arrive"). (12)
  SessionNotifier consults its dedupe set (no re-alert spam) and all notifications use a new
  monochrome status icon (the adaptive launcher tinted into a blob). (13) The accessibility
  settings highlight extra is a proper Bundle again. (14) Presence online window 5 → 20 min
  (covers the 15-min heartbeat floor). (15) QrScanner closes its ML Kit handle; allowBackup
  off; consent modal dedup is process-durable; remote-touch resets per session; data-saver
  resets per session. Security fixes: the pairing token was DECORATIVE (rules verified nothing —
  anyone who guessed the 6-char doc id could claim a pairing); redemption now proves knowledge
  of the 80-bit token SERVER-SIDE (claimToken == stored token) — probe cases N17/N18 prove the
  attack is closed. Signal writes are gated on sessionEndsAt server-side; presence reads require
  an ACTIVE relationship (no more ex-partner leak). Infra fixes: the three kill-push tiers now
  CLAIM a doc (preconditioned write) before sending — no duplicate pushes; per-doc errors no
  longer abort the sweep; stale REQUESTED docs are lazily EXPIRED (no eternal re-fetches);
  /health exposes counts only; CORS dropped; CI runs with contents:read and 7-day artifacts.
  NOTE: v0.20.0↔v0.21.0 pairing is version-locked (both phones must be on this build — the
  invitation schema gained the token field).
- **Phase 16 ✅ (v0.20.0, versionCode 39) — TAB RESTRUCTURE + HOME SHOWCASE + 15 LANGUAGES +
  PRIVACY DOCS:** Owner review of build 38 drove five visible changes and zero security-logic
  changes. (1) Bottom nav is now হোম · ফোন · লাইভ লোকেশন · সেটিংস — the একটিভিটি tab is gone
  (its session-activity + paired-phones cards merged into Settings) and the Live-location tab
  is an honest placeholder ("coming in a future update", nothing collected — Owner: work starts
  later). (2) Home is an app SHOWCASE: hero welcome card (identity + one-line promise + sign-in
  for signed-out users), a "what this app can do" feature grid with honest explainer popups,
  and one compact setup strip — the technical 2×2 status grid, device list and quick-action
  tiles moved to Settings. (3) Settings gained a user PROFILE (editable display name → Firebase
  profile + users/{uid}), a 15-language selector (English default on fresh install; bn, hi, ar,
  es, fr, pt, ru, id, ur, tr, de, zh, ja, ne; applied via attachBaseContext Locale wrap +
  activity recreate; native names never translated), full in-app PRIVACY POLICY + USAGE RULES
  documents (EN + BN), a one-tap TEST NOTIFICATION probe on the real session-request channel,
  an About dialog WITHOUT Firebase project/app ids (privacy fix), and sign-out as the last row.
  (4) The duplicate add-phone FAB is removed — the permanent top card is the single entry.
  (5) Copy/Save/Share confirm themselves with toasts. New res/values-XX string files for 13
  locales; privacy/rules bodies intentionally EN+BN only.
- **Phase 11.8 ✅ (v0.18.1, versionCode 37) — CONNECT-FLOW DISCOVERABILITY FIX:** Owner report
  (with screenshots) that the helper-side QR scanner and code import were invisible — root
  cause: Phase 11 (v0.13.0) buried the helper section at the bottom of the long phone tab and
  Phase 11.5 (v0.14.0) then moved the whole connect flow behind the small FAB sheet, while the
  Owner's test phone was still on v0.13.0 (build 31), five releases behind. Fix: a permanent
  always-visible "ফোন যুক্ত করুন · দুই ভাবে" card near the top of the phone tab with two
  one-tap actions — "QR স্ক্যান · সাহায্য করব" (same QrScanDialog → same Phase-12 scan-to-setup
  journey) and "কোড ইমপোর্ট · নতুন কোড বানান" (opens the pair sheet); tab-level dialog guarded
  against double-render; empty-state hint points at the card. No backend/rules/signaling change.
- **Phase 14 ✅ (infra, APK unchanged — versionCode stays 36→37) — KILL-PUSH PERMANENT TIER on
  Cloudflare Workers (free plan):** Owner opened a Cloudflare account and set the infra policy
  (no paid relay — free limits first; simple shared-token auth to start, tighten later; publish
  Uptodown first, Play Store after observation). `cloudflare/killpush-worker.js` is a
  zero-dependency Web-Crypto port of the proven kill-push sweep (Firestore REST query of fresh
  REQUESTED asks → fcmTokens lookup → high-priority FCM → idempotent mark + dead-token cleanup)
  with an every-minute Cron Trigger (permanent 24/7, ~60 s worst-case latency inside the
  2-minute answer window), `POST /sweep` behind a timing-safe shared `KILL_TOKEN`, and an open
  `GET /health`. Free-tier usage <2% of limits. Deployed via Cloudflare Workers Builds
  (Git-connected auto-deploy on push): `wrangler.toml` at the repo root (`name` =
  "family-remote-support" — must match the build project, `main` = `cloudflare/killpush-worker.js`,
  cron `* * * * *` from `[triggers]`, observability on). Firestore database id verified LIVE via
  the service account: this project's database is literally named `default` (FIRESTORE_NATIVE;
  `(default)` 404s) — so the code's `/databases/default/` is exactly correct and was NOT changed.
  Setup guide: `docs/CLOUDFLARE_SETUP.md` (Bangla — Workers Builds flow + manual alternative).
  No app code, no rules change; sandbox + GitHub Actions tiers keep running.
- **Phase 11.6 ✅ (v0.15.0, versionCode 33) — DESIGN SYSTEM + DARK MODE:** one design
  source (`ui/Theme.kt`: light #246BFD blue + full dark scheme, senior type scale,
  shapes/spacing tokens), Settings appearance group (System/Light/Dark, persisted,
  flash-free first frame), `StatusBadge` (color+icon+text) across consent/activity/QR,
  200dp white-plate QR with last-30 s warning, Guest countdown chip, friendly bilingual
  errors, permission-wizard progress circles, ⓘ popups, 48dp touch targets, per-tab
  scroll + imePadding, theme-aware window background + two vector illustrations. No
  fake data anywhere; all Firestore/rules/FCM/WebRTC logic untouched.
- **Phase 11.7 ✅ (v0.16.0, versionCode 34) — REAL LOGIN/SIGN-UP GATE:** the app now
  BEGINS at a full-screen AuthGate (hero, tagline, trust chip, Login/Sign-up pill
  toggle, name/email/password/confirm with inline errors, password reset, Google
  option) per Owner direction; Email/Password provider enabled in Firebase; sign-in
  gated wizard auto-open; sign-out returns to the gate.
- **Phase 12 ✅ (v0.17.0, versionCode 35) — ROLE-TYPED QR + SCAN→SETUP:** Family and
  Guest codes are visually distinct (560px ECC-H QR with a white center plate: 👪
  Family / ⏳ Guest glyph, F/G fallback), the payload carries a cosmetic role marker
  (`&k=fam|gst`), the scanner shows a Bangla viewfinder with a transparent center +
  legend chips, and scanning opens a role-preview → confirm → AUTO-SETUP sheet. The
  final role still comes from the server transaction; rules untouched — a guest can
  never become family.
- **Phase 13 ✅ (v0.18.0, versionCode 36) — SIGN-OUT HYGIENE + CI RELEASE GATE:**
  signing out now deletes this device's `devicePresence` heartbeat and its
  `fcmTokens` documents (rules-allowed self-deletes, no rules change) BEFORE auth is
  cleared — paired phones stop seeing "Online" immediately and a signed-out phone
  stops receiving session-request push; best-effort with an honest notice on the
  login screen if the network failed. The periodic heartbeat work is intentionally
  left scheduled (the worker no-ops signed-out). CI now runs
  `scripts/verify-apk-axml.mjs` against every built release APK (versionCode INT_DEC
  + versionName + v2 signature + stale-version probe) and posts the result to the
  run summary — the previously manual Owner-side gate is automated.
- **Phase 0–6 ✅** — planning, skeleton, Firebase + Google Sign-In, device registry, pairing
  (code + QR + Copy/Save/Share), presence + FCM registration + QR scan + revoke, and the
  **support session consent flow** — Start session → 2-min Allow/Deny ask → 15-min auto-ending
  session. Verified end-to-end on two Google accounts by the Owner (v0.7.1) AND at the data
  layer (ENDED + EXPIRED transitions confirmed in Firestore via the service account).
- **Phase 7 🚧 (v0.8.3, versionCode 17)** — **live screen share (view only)**:
  - Recipient taps **Share screen** on an ACTIVE session → system MediaProjection consent →
    a `mediaProjection` foreground service (notification shown) captures ~720p @ 15 fps
    (20 fps since v0.9.3).
    A small **self-preview** ("this is what the helper sees") proves the capture works.
  - Helper taps **Watch screen** → the recipient's engine posts a WebRTC offer → helper
    answers → live video renders in the app. Either side can stop; the session ending (or
    timing out) stops everything automatically.
  - **v0.8.3 (bigger picture + self-healing connection):**
    - **Runtime-configurable TURN**: the free public relay the app shipped with
      (openrelay.metered.ca) was verified DEAD in Oct 2025 (UDP silent, TCP refused) —
      without a relay, two phones on different carrier networks (CGNAT) usually cannot
      connect at all. The engine now reads optional TURN credentials from a
      `config/turn` Firestore document (written by the Owner's service account,
      read-only for apps) at every session start; credentials can be rotated later
      WITHOUT a new APK. Empty config ⇒ STUN-only (same Wi-Fi / hotspot still works).
      Candidate gathering is now `GATHER_CONTINUALLY`.
    - **Self-healing watch rounds**: a "watch" is now accepted in ANY state while the
      recipient's capture is alive — previously a watch arriving while the recipient
      showed "Connection failed" was IGNORED, so the helper waited forever on
      "Asked the recipient's phone…". A failed round on the recipient no longer kills
      the share: only the PeerConnection is rebuilt and the engine returns to
      WAITING_PEER (no "Stop sharing" + re-consent needed).
    - **Helper auto-retry**: stuck stages (no offer within 12 s, no answer within 12 s,
      no video within 14 s, or a hard FAILED) trigger an automatic fresh round — new
      epoch + new PeerConnection + new "watch" — up to 3 retries (budget refills on
      every success). Only after the budget is spent does the manual advice appear.
    - **Network self-diagnosis**: while gathering, the app counts its candidates by
      type and shows "Network check — direct: N · via STUN: M · via relay: K"; K>0 on
      a screenshot proves a relay was reachable.
    - **Bigger picture**: the helper's video is sized to the real screen aspect ratio
      (decoded frame size published by the engine), capped to fit, and a tap opens a
      **full-screen viewer** (black, edge-to-edge); the helper's screen stays on while
      LIVE. The recipient's self-preview grew from 120 dp to 160 dp.
  - **v0.8.2 fix (black surface even while the watchdog said "Live ✓"):** the render
    surface was attached inside the Compose `AndroidView` factory and silently detached
    again a frame later, when the very same `DisposableEffect` restarted (its
    dispose-after-attach ordering) — frames kept flowing and were even counted, while
    BOTH surfaces (helper video + recipient self-preview) stayed black. Attachment now
    happens in the effect body (after the view key settles) and is re-asserted on every
    recomposition. A fresh "watch" round also resets the remote-description state so a
    re-watch's answer-time ICE candidates can no longer be applied against the previous
    round. Plus: the helper's stale "Request sent…" line is cleared once the session is
    ACTIVE.
  - **v0.8.1 fixes (black-screen report):**
    - **Epoch rounds**: every signal carries a per-round `ep` token; stale documents from an
      earlier round in Firestore are now ignored instead of poisoning a fresh negotiation
      (the main cause of the black "Answer sent — connecting video…" hang).
    - **ICE restart on re-watch**: each new "watch" produces an offer with brand-new ICE
      credentials and re-gathered candidates (re-watching used to leave the helper with
      zero candidates).
    - **Stale-callback guards** so a closing PeerConnection cannot corrupt a fresh round
      (spurious "Connection failed" messages).
    - **Honest status + frame watchdog**: helper shows "Connection established…",
      "Live — receiving the screen ✓" on first decoded frame, or an explicit
      "Connected, but no video is arriving" warning; "Stop watching" no longer sends "bye",
      so the recipient keeps sharing and the helper can simply watch again.
    - **VP8 preferred** (software codec — identical behaviour on every phone).
  - **No signaling server**: offers/answers/ICE travel as short-lived Firestore docs under
    `supportSessions/{id}/signal`, addressed to one reader (`aud`) — the security rules
    re-check participant, direction, ACTIVE status and payload size server-side.
  - WebRTC via `io.getstream:stream-webrtc-android:1.3.8` (org.webrtc API), ARM ABIs only
    to keep the APK lean. (Touch control arrived in Phase 8.)
  - Rules are now published by the automation via the project service account
    (`scripts/publish-firestore-rules.mjs`) — no console paste needed anymore.
- **Phase 8 🚧 (v0.9.0, versionCode 18) — REMOTE ASSIST (assisted control):**
  - The helper can now not only SEE the screen but also TAP on it. A **"Touch control"
    switch** on the helper's viewer turns the picture into a remote touch surface: tapping
    the picture (inline or full-screen) sends a normalized tap to the recipient's phone.
    **◀ Back / ⌂ Home / ▦ Recents** buttons dispatch the global navigation actions.
  - On the recipient the taps are performed by **`AssistService`** — an accessibility
    service with `canPerformGestures=true` and **`canRetrieveWindowContent=false`**: it is
    a finger, not an eye — it READS NOTHING from the screen. The grantor enables it once
    via a clear "Turn on Remote assist" button (opens system Settings → Accessibility) and
    can switch it off any time; the share card always shows the current state.
  - Trust chain (same as the video): commands travel the Firestore signal queue as
    `cmd`/`cmdack` docs — only the other participant of an ACTIVE session can write them
    (server-enforced), each carries the CURRENT negotiation epoch (stale commands from an
    earlier round are inert), and the engine drops them the moment the session/capture
    ends. Every command is answered with a delivery ack, so the helper's UI says
    "Tap delivered ✓" or "Remote assist is switched off there" — never a silent failure.
  - Coordinate mapping is resolution-independent: the helper's letterboxed video tap is
    converted to (0..1) normalized coordinates and re-scaled to the recipient's real
    display (maximumWindowMetrics / getRealSize — status + navigation bars included,
    exactly the space the video shows) before `dispatchGesture` injects the tap.
- **Since v0.9.0 (fixes, no new phases):** v0.9.1 — runtime metered.ca TURN via the
  `config/turn` Firestore doc (free tier 500MB/month, burns only on cross-network relay);
  v0.9.2 — the three forensics-proven root causes of the black/dead picture fixed
  (permanent proxy sink for the renderer race, every SDP failure routed to diagnostics
  instead of a silent dead-end, TURN-config read capped at 5s) + on-screen Diagnostics
  panel; v0.9.3 — bitrate floor (min 800kbps / max 2.5Mbps, MAINTAIN_RESOLUTION so text
  stays readable) + 20 fps capture + PERSISTENT assist-off warning with an actionable
  hint (the tap pipeline itself was proven working — the recipient's Accessibility
  service was simply switched off) + the About panel shows the REAL version;
  v0.9.5 — enablement-UX: a first-open Permission Wizard with a Bengali guide that opens
  the RIGHT Accessibility switch (highlighted) instead of Android's generic
  "Accessibility menu shortcut" + a dropped-tap warning banner; v0.9.6 — pixel-perfect
  touch (taps now map onto the REAL display instead of the smaller app window — the
  root cause of "pressed h, tapped u"), INSTANT taps (WebRTC data channel, sub-100 ms),
  30 fps 1536-class capture; v0.9.7 — the owner-tunable `config/quality` Firestore doc
  (codec vp8/h264, 10–60 fps, bitrate floor/ceiling — flipped remotely, no new APK),
  the hardware-H264 path with an on-screen capability probe ("codec probe — H264
  enc=Y dec=Y …"), negotiated-codec proof in diagnostics, and automatic VP8/30fps
  fallback whenever hardware H264 is unavailable; v0.9.8 — FCM kill-push (Phase 8.2):
  a session request now reaches the recipient even when Android has killed the app —
  a sweep service (sandbox mini-service polling every 5 s, plus a GitHub Actions cron
  backstop, both running the same `scripts/fcm-kill-push.mjs`) finds fresh REQUESTED
  sessions and sends a high-priority FCM notification to the recipient's registered
  tokens; the OS displays it in the `support_session_requests` channel from the killed
  state, and tapping it cold-starts the app into the in-app ask card. Idempotent
  (killPushSentAt mark), only pushes asks whose 2-minute answer window is still open,
  auto-deletes UNREGISTERED tokens, and ships no new app dependencies; v0.9.9 —
  remote SWIPE and LONG-PRESS join the tap (Phase 8.3): the helper's real drag
  duration travels with each swipe (slow finger = slow scroll), long-press opens
  context menus, and both land with the same real-display precision as taps —
  still zero window-content retrieval. Plus low-bitrate-when-relayed: the sender
  checks WebRTC stats 6 s after connect and, if the selected path is a TURN
  relay, caps the stream at 1500 kbps so the metered.ca free tier lasts instead
  of burning in ~17 minutes (direct/hotspot never capped).
- **Security hardening ✅ (v0.10.0, versionCode 28) — roadmap Phase 9:**
  - **Runtime negative-probe of the LIVE rules** (`scripts/rules-negative-probe.mjs`): a
    synthetic "rules-probe" identity (self-signed Firebase custom token → Identity Toolkit
    ID token) fires 12 hostile paths against production Firestore — reading another user's
    profile/token, listing sessions/invitations, writing config, creating a session without
    an ACTIVE relationship, injecting a signal/cmd into a real session, oversized/too-short
    FCM tokens, mutating a real session, deleting a relationship — **all 12 refused with
    403** (positive control: the probe writes+deletes its own presence doc). No secrets in
    repo, no project-state residue (probe user deleted, throwaway doc removed).
  - **Replay/abuse guards on the assist injector** (engine): Firestore `cmd` signals must
    be fresh (server `createdAt` ≤ 15 s — `SignalingRepo.watch` now passes it), payloads
    ≤ 4 KB on both transports, coordinates must be finite and are clamped to 0..1 at the
    boundary (AssistService re-clamps — two independent fences), durations clamped, and a
    sliding-window rate cap (25 cmds/s) stops gesture floods. Every refused command now
    acks truthfully (`bad-payload` / `rate` / `assist-off`) so the helper's UI never lies.
  - **Rules tightening**: `fcmTokens` writes are type-checked (`uid`/`deviceId`/`token`
    strings) and size-bounded (32–4096 chars; real tokens are ~142) — deployed live and
    readback-verified (ruleset fc6d8ec0).
  - **Secure-logging audit**: the app ships **zero** `android.util.Log` calls — the only
    diagnostics are the in-app 14-line ring buffer, which never leaves the device and
    never contains tokens/emails. Verified by grep across all sources.
- **Guest mode ✅ (v0.11.0, versionCode 29) — roadmap Phase 10:**
  - **Two pairing modes**: the "needs help" phone now creates either a FAMILY code
    (permanent trusted link — unchanged) or a GUEST code — a short, server-bounded
    2-hour link for one-time outside help. The invitation doc carries a frozen
    `kind` field; the UI labels the live code ("Family কোড · স্থায়ী" vs
    "Guest কোড · ২ ঘণ্টা") so the owner always knows which window they opened.
  - **Server-enforced guest window**: a guest relationship stores
    `guestExpiresAt` (client claims now+2 h; the rules re-bound it to
    `request.time + 3 h` so no client can mint a longer-lived guest). Sessions
    may only be ASKED while the window is live; the rules also require a
    session's `kind` to match the relationship's kind.
  - **Session-scoped guest authority**: a granted GUEST session can never
    outlive the guest link — the grant transaction caps `sessionEndsAt` at
    min(15 min, guest window), and the rules re-verify that cap server-side.
    Stale guest links are lazily expired (ACTIVE → EXPIRED) by whichever app
    notices first, with rules allowing exactly that transition.
  - **guest ≠ family, absolutely**: a guest code can never attach to (or
    convert) a family link and vice versa — rejected in the redeem transaction
    AND in the rules (re-activation requires the SAME kind on both sides).
    The documented way out of a guest pair is an explicit "Remove · সরান"
    button (DELETE — rules allow it for guest docs only, never family),
    after which a fresh family pairing may reuse the pair key.
  - **UI honesty**: relationship rows show "Family · স্থায়ী" or
    "Guest (সাময়িক) · বাকি Xঘ Yমি" badges (30 s refresh); the consent card,
    the waiting line and the active-session card all carry the
    "Guest (সাময়িক)" badge so the recipient always knows a temporary helper
    is connected. Expired guests show a clear "মেয়াদ শেষ — নতুন Guest কোড দিন" state.
  - **Rules proven, not assumed**: the negative-probe suite gains Phase 10
    runtime probes (guest invitation + REST-commit redeem simulation, an
    over-long guest window refused, family-into-guest re-activation refused,
    a live guest session ask allowed then refused after the window passes) —
    all executed against PRODUCTION Firestore with synthetic identities.
- **Phase 8.3 completed ✅ (v0.12.0, versionCode 30) — TYPING + DATA SAVER:** the two
  deferred items of the remote-touch roadmap (§31.5) ship:
  - **Remote typing**: the helper gets a "⌨ Type text · লেখা টাইপ করুন" button (Touch
    control section) → an honest bilingual dialog (500-char cap, "replaces the field's
    current content" said in plain words) → the text rides the same epoch-gated
    `cmd` channel → the recipient's assist service finds the FOCUSED editable field
    (depth-budgeted search over every retrievable window — the open IME can BE the
    active window) and places it via `ACTION_SET_TEXT`. Every outcome acks truthfully:
    "Text delivered ✓" / "no focused field — tap it first" / "field refused the text" /
    assist-off. Trust-model update, stated honestly everywhere the user looks: the
    service now has `canRetrieveWindowContent=true` — its ONLY consumer is the
    focused-field search, which reads capability flags but never node text; nothing
    seen is logged (diag records length only), stored or transmitted, and no API
    exposes it.
  - **Data saver (helper toggle)**: a "Data saver · ছবি হালকা" switch in the video
    panel caps the stream at a hard 600 kbps (below the automatic 1500 kbps relay cap)
    mid-session without restarting capture; OFF restores the normal budget
    (relay-capped if the path is relayed). Same truthful ack as every command.
  - **Privacy copy updated** in the recipient's assist card, the setup guide and the
    system service description (English + Bangla): "the service looks at the screen
    only to find the focused text field; the app never reads, stores or sends your
    screen text."
- **Phase 11 ✅ (v0.13.0, versionCode 31) — APP SHELL: BOTTOM NAV + TOP BAR:** the one
- **Phase 11.5 ✅ (v0.14.0, versionCode 32) — LESS TEXT, MORE STRUCTURE:** every long explanation paragraph moved behind an ⓘ info popup (AlertDialog); paired phones / devices / activity are now chat-style List Tiles (avatar + name + sub-text + Family/Guest badge); the ফোন tab got an ExtendedFAB that opens a pairing bottom sheet (Family/Guest options + code entry + QR scan); tapping a paired phone opens an action bottom sheet (start session / revoke / remove); the invite code card got a ⋮ dropdown (copy / save QR / share); settings rows became icon+description tiles with a REAL notification toggle (reads system state; enable = runtime permission, disable = jumps to system notification settings) and a Remote-assist status tile; home got a 2×2 icon status grid (permissions / this phone / online / push) + quick-action tiles + honest compact error card. Zero security changes — same Firestore actions, rules re-verify; texts moved, not deleted.
  long scroll became a real mobile app shape (Owner brief: "bottom 4 buttons — home,
  settings & others; top notification icon + activity"):
  - **Four tabs (Material 3 `NavigationBar`, Bangla labels, icons-core)**: হোম (version,
    the recipient's Allow/Deny consent card at the VERY TOP when a request arrives,
    permission card + wizard, this-device status, quick actions) · ফোন (the full
    pairing card: create/scan/redeem + paired phones + session actions) · একটিভিটি
    (honest activity feed: live session, last-session line fetched once on the
    open→closed transition, paired-phone presence) · সেটিংস (account, about).
  - **Top bar**: app name + live presence chip (green-ish dot while the heartbeat is
    fresh) + a notification bell with a badge dot whenever a session ask is pending —
    tapping jumps to the activity tab. The permission wizard is an app-level overlay
    now, so switching tabs never closes it mid-step.
  - **Layout bugs fixed (screenshot-proven)**: `StatusRow` became stacked label/value —
    a long value can no longer glue to its label ("অনলাইনOnline ✓") or crush it into
    one-char-per-line verticals; paired-phone rows became vertical sub-cards with
    full-width buttons BELOW the info (the side-by-side Revoke pill that squeezed
    "last seen…" into vertical letters and turned Start-session into an oval is gone);
    device-model and presence each get their own line.
  - Zero security changes: same Firestore queries/actions, rules re-verify everything;
    the home-tab consent card calls the same `grantSession`/`denySession`.
- **Phase 9 ✅ (v0.9.4, versionCode 22) — FAMILY UI POLISH (T0–T3):**
  - **T0 — warm family theme**: one fixed light Material 3 scheme (warm amber/brown
    primary, warm surfaces — no cold corporate blue) + a senior type scale
    (body 14→16sp, small 12→14sp, bolder section titles), applied from the single
    `MaterialTheme` wrapper. Zero logic touched.
  - **T1 — consistent layout**: every section card uses one `SectionCard` (uniform
    padding/spacing/title); primary actions are full-width ≥52dp `BigButton`s and
    secondary actions ≥48dp; pairing — the heart of the app — moved up right under
    Account; the dev-console rows (package / Firebase ids / next milestone) now live
    in a collapsed "About · অ্যাপ সম্পর্কে" card; the dead "Phase 2 build check" card
    is retired.
  - **T2 — bilingual senior flow**: family-facing copy is বাংলা-first with English
    kept for technical strings; phase-number prefixes ("Phase 4 — …") removed from
    user-visible titles; the pairing code renders headline-size in the theme's
    primary color; the consent card asks in Bangla with Allow/Deny as two
    weight-equal big buttons; session state lines are Bangla-first.
  - **T3 — touch-control overlay polish**: the helper's live picture shows a warm
    rim + a "REMOTE TOUCH ON · টাচ চালু" badge (inline AND full-screen) whenever
    taps go remote; ◀ Back / ⌂ Home / ▦ Recents became equal-width ≥48dp buttons;
    the tiny full-screen "✕ Close" text became a real ≥48dp button; the
    recipient's Remote-assist state line is now bold bilingual with a prominent
    one-tap setup button — the exact step the v0.9.3 forensics showed being missed.

## Firestore

- Database created via the current Firebase console flow → database id is **`default`**
  (NOT the legacy `(default)`). All access goes through `Fb.kt`
  (`FirebaseFirestore.getInstance(BuildConfig.FIRESTORE_DATABASE_ID)`), overridable in CI
  via the `FIRESTORE_DATABASE_ID` env var.
- Security rules: `firestore.rules` (Phase 3: users, users/{uid}/devices, pairingInvitations,
  trustedDeviceRelationships; Phase 5: devicePresence + fcmTokens; Phase 6: supportSessions;
  Phase 7: supportSessions/{id}/signal; catch-all deny). Since v0.8.0 the automation publishes
  rules itself via the project service account (`scripts/publish-firestore-rules.mjs`) —
  the Owner's console paste path is retired.
- Realtime Database exists in the project but is locked deny-all and unused by the app.

## Build

Every push to `main` runs the "Android Build" workflow and uploads `app-release-apk` and
`app-debug-apk` artifacts. Release APKs are signed with the CI keystore (GitHub Secrets),
so every version over-installs cleanly on the Owner's phone. Since v0.18.0 the workflow
also runs `scripts/verify-apk-axml.mjs` against the built release APK — versionCode
(INT_DEC), versionName, stale-version probe and the v2 signing block are asserted in CI
and echoed into the run summary (exit 1 fails the build).

## Tech notes

- Kotlin 2.0.20 + Jetpack Compose (BOM 2024.09.03), AGP 8.5.2, JDK 17
- Firebase BoM 33.4.0 (firestore 25.1.0, auth), Credential Manager Google Sign-In
- minSdk 26 / targetSdk 34
- Every Firestore round-trip has a hard 30 s timeout (`awaitWithTimeout`) + actionable
  Bengali/English error mapping (`describeFirestoreError`)
- UI language: 15-language system (bn/en/ar/de/es/fr/hi/id/ja/ne/pt/ru/tr/ur/zh) with an
  in-app language preference; notifications localized too (Phase 9 → 18.7); default fallback English
