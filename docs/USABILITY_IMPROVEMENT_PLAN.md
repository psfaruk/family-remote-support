# USABILITY IMPROVEMENT PLAN — Phases 1–8

**Wave:** Usability, Feature Completion & Reliability Upgrade · **Branch:** `feature/usability-completion-wave` (from `main` @ `d414c7f`, v0.57.0/79)
**Basis:** `docs/USABILITY_COMPLETION_AUDIT.md` (Phase 0, same commit) — the audit is binding; this plan maps its findings to ordered, reviewable phases.
**Identity:** Clear Skies retained — **no new visual redesign**. Deep-sky primary, soft-teal active states, warm-sunlight warnings/temporary access, warm off-white background, white cards, existing light/dark themes, existing senior typography.

---

## 0. Standing rules for every phase (from the master prompt)

1. **Before each phase commit** (recorded in worklog §106+): files to change, expected behavior, risk level, tests required.
2. **After each phase commit**: what changed, what was verified (CI evidence), what remains incomplete.
3. Commits small & descriptive; push → PR checks must be green before the next phase starts (no local SDK this session — **CI is the only build gate**).
4. **No auto-merge to main**; PR review is the Owner's.
5. **No rules changes, no Worker/Manifest/CI changes, no secrets touched.** Any security-relevant backend change is a separate proposal wave with the probe battery.
6. **No new Firestore listeners beyond the sanctioned patterns** (one shared HomeViewModel set; screen-scoped single-doc watchers like TrackingDetailScreen). **No background polling.**
7. Every new user-facing string lands in **all 15 locales** in the same commit (bn + en authored; 13 others translated — no fallback left behind). Existing `stringResource` discipline: zero hardcoded UI literals.
8. Existing JVM tests must stay green; any route/label change updates `NotifCenterTest`/`DeepLinkMatrixTest` literal guards **in the same commit**.
9. Version bumps per repo convention (one bump per shipped phase-wave; worklog entry per phase).
10. Claims ladder per audit §15 — never claim device verification.

---

## Phase 1 — UX simplification & integrity hygiene (risk: LOW; no backend)

**Files:** `ui/nav/AppNav.kt`, `ui/tracking/TrackingTab.kt`, `ui/home/SessionScreens.kt`, `ui/home/SessionFlowScreen.kt`, `ui/notifications/NotificationsScreen.kt`, `ui/home/FamilyScreens.kt`, `AskNotifier.kt`, `ScreenShareService.kt`, strings ×15.

**Behavior:**
- Sign-out teardown: on sign-out invoke (launch-coroutine, best-effort) `deleteOwnPresenceAndToken`, `revokeLocationAuthorizationsOnStop`, `clearSavedPlacesLocalCache`, and stop active sharing services, then `signOut()` — existing helpers only, zero new backend surface.
- `ScreenShareService` FGS notification deep-links to the active session surface (same route family as the ask notification) instead of bare MainActivity.
- TrackingTab gains the missing error branch (ErrorPanel + retry) matching Home/Family.
- "Ended by" row: map raw uid → "this device"/nickname fallback (never a bare uid).
- AskNotifier: wrap `appContext` via `LangPrefBus.wrap` before the three `notif_result_open_app` lookups (:318/:347/:364).
- Flow ✕: dedicated `cd_exit_flow` contentDescription (semantic: exit the flow, not "cancel").
- Notification rows: `Modifier.semantics { role = Role.Button; onClickLabel }` + unread state exposed ("unread"/"read" description).
- Member detail: add "View location" action tile (routes to `tracking/{relId}`) under the actions card — location stays reachable for elders from the person's page.

**Tests required:** NotifCenterTest literals unchanged; new JVM test for the endedBy fallback mapping (pure fn). CI: PR checks green.

---

## Phase 2 — Tracking completion: the real map experience (risk: MEDIUM; UI-heavy, no rules)

**Files:** `ui/tracking/TrackingTab.kt`, **new** `ui/tracking/TrackingMap.kt`, `ui/components/LocationSharingControls.kt`, `ui/tracking/TrackingDetailScreen.kt` (extract freshness helper to shared use), `LiveLocationRepo.kt` (read-only getter exposure for current scope/retention), strings ×15.

**Behavior:**
- Tracking tab root becomes the map surface: map occupies the main space (osmdroid `MapView`, existing dependency + App-level config), authorized member selector (chips from the existing HomeViewModel rel set — no new listeners), bottom info panel (selected person: name, freshness word + last-updated + accuracy), own-sharing status + controls, recenter + zoom controls, **OSM attribution visible**, tile policy respected (no bulk download; cache already capped).
- Map markers show nickname + freshness (LIVE ≤90 s / STALE ≤10 min / OFFLINE — the existing thresholds, shared helper); **an old coordinate is never labeled LIVE**; last-updated always visible.
- Location watch on the map = the sanctioned single-doc screen-scoped watcher (exactly the TrackingDetailScreen pattern), one member at a time, disposed on leave.
- Honest states: no permission (explain + hand-off), sharing-off counterpart, no data yet, offline tiles (message, no fake markers), empty family (calm empty state + "Add a new phone" entry).
- **Scope picker in `LocationSharingControls`** — before enabling, plain-language explanation of each scope: *share once · share temporarily (until a time you set) · share until I stop*, plus "keep history" toggle with retention choice (24 h / 7 d / 30 d) and what that means. Writes via existing `setScopeKind`/`setRetentionKind`; TEMPORARY asks for duration; ONCE honored by the service's existing stop-after-first-write. **Stop Sharing stays always visible while sharing.**
- No route changes in this phase (map lives in the existing tab root); detail screen keeps its fact role.

**Tests required:** JVM — scope-selection state mapping (picker state → LocationSharingPrefs kinds), freshness thresholds (extracted pure helper). CI green; map requires **device verification** (recorded as such — tiles, gesture, markers).

**Quota note:** one screen-scoped single-doc listener while the map is open — identical shape to the already-sanctioned detail-screen watcher; zero new persistent listeners.

---

## Phase 3 — Places & history: real screens, no dead ends (risk: MEDIUM)

**Files:** **new** `ui/tracking/PlacesScreen.kt` (+ place editor sheet inside it), **new** `ui/tracking/HistoryScreen.kt`, `ui/nav/AppNav.kt` (real routes + titles; WipTab removed from these two routes), `NotifCenter.kt` (place_alert row → `tracking/places`), `NotifCenterTest.kt`, `DeepLinkMatrixTest.kt`, strings ×15.

**Behavior:**
- **PlacesScreen** (route `tracking/places`, entered from Tracking tab header + member detail where relevant): list of saved places (name, radius, arrival/departure toggles, cooldown, active status), add place (name + radius slider 50–1000 m + toggles), edit, delete with confirmation; uses `PlaceAlertRepo` CRUD as-is (cap 20 client-side, per existing repo); empty state explains "Get a notification when someone arrives at Home, School…".
- Both place-alert notification routes (tray + notification-center row) now open the real Places screen — the last notification dead-end dies; DeepLinkMatrixTest extended to the new route.
- **HistoryScreen** (route `tracking/{relId}/history`, entered from Tracking detail "Location history" tile): selectable day/period (within retention), record rows (time, freshness-honest labels, accuracy), journey summary where MovementClassifier evidence exists, delete-day/delete-all behind confirmation (existing repo APIs; retention rules remain the authority — UI never claims to keep more than retention allows).
- History empty state is honest: "History is empty — turn on 'keep history' when sharing" (ties to Phase 2's scope picker; without WITH_HISTORY scope no records exist — by design).
- `trackingHistory()` helper wired; WipTab component deleted if left with zero call sites.

**Tests required:** route resolution for both new routes; NotifCenter place_alert mapping update; history day-picker state (pure). CI green; device verification for place alerts firing + notification taps.

---

## Phase 4 — Remote support usability (risk: LOW-MEDIUM; one doc + UI polish)

**Files:** **new** `docs/RECIPIENT_LIVE_FRAME_EVIDENCE_PROPOSAL.md`, `ui/home/SessionViewer.kt`, `ui/home/SessionFlowScreen.kt` (if ✕ not yet done in Phase 1), strings ×15.

**Behavior:**
- **Recipient-LIVE proposal (doc only — no engine change this wave):** technical proposal + test plan for deriving recipient-side LIVE from first received frame evidence (mirroring the helper-side watchdog), listing affected engine call sites, the reconnect interplay (DISCONNECTED keeps LIVE + interrupted info today), and the probe/QA battery required. Owner decides separately.
- Nav-injection row (Back/Home/Recents): `maxLines` + adaptive layout so bn/en labels never clip at 360dp/1.3×.
- Remote-touch overlay: add semantics role/state text ("remote control surface — active only while live") + document the TalkBack limitation honestly in the proposal; Stop/End remain text-labeled alternatives.
- Consent/permission journey: verified already honest (one permission per window, auto-skip granted, no fake success); copy polish only where bn sentences read awkward.

**Tests required:** existing SessionStaleTest stays green; no new engine code. CI green.

---

## Phase 5 — Notification & navigation integrity (risk: LOW)

**Files:** `SessionNotifier.kt` (delete), `SessionPush.kt` (remove dead `setup`/`probeSetup` or wire a real Settings row — decision below), `AskNotifier.kt` KDoc updates, tests, strings if any label added.

**Behavior:**
- **Delete dead `SessionNotifier`** (with worklog quota note: the backgrounded-ask path is FCM `/notify` + killed-app fallback by design; wiring a second REQUESTED watcher would be a duplicate listener — against quota discipline). Deleting removes the designed-overlap risk instead of arming it.
- Remove `SessionPush.setup`/`probeSetup` dead surface (the Settings "push test" row that would read it does not exist; the existing test-notification row posts locally and stays).
- Full notification-route sweep: every tray notification type re-verified against `frs.route` handling + matrix test; unknown types still fall back safely.
- The `record*Transitions` recorders stay **documented-as-dead** (not wired): wiring them means diffing listeners per event source = new traffic; the FCM-side events cover the tray today. Decision recorded in worklog.

**Tests required:** NotifCenterTest/DeepLinkMatrixTest green after deletions; repo-wide grep for zero remaining references. CI green.

---

## Phase 6 — Localization parity & accessibility (risk: LOW; volume work)

**Files:** 14 `values-*/strings.xml`, `ScreenShareEngine.kt`, `SessionRepo.kt` (bilingual literal extraction), semantics pass files (`NotificationsScreen.kt`, `Cards.kt`, `Buttons.kt`, `SettingsTab.kt`, `Badges.kt`, `PermissionWizard.kt`), `values/strings.xml:16` comment.

**Behavior:**
- Translate the **45 missing keys into all 13 non-bn locales** (34 notification-UX keys first — tray Allow/Deny/answers/results become truly localized).
- Backfill the highest-visibility untranslated values (~91/locale) in priority order: notification strings, tracking/places strings, setup explainers; remaining long-tail can be a follow-up — **parity table re-run and recorded after**.
- Extract the EN+BN hardcoded literals (ScreenShareEngine :1700–1736, SessionRepo :147–250) into resources ×15; keep the bilingual-pair style in bn+en values where the message intentionally reads both.
- A11y: `Role.Button`/`onClickLabel` on all custom clickables; unread dot gets text alternative; `⏳`/`✓` glyphs get contentDescription; language rows get proper selection semantics.
- Fix `strings.xml:16` stale comment (bn default).

**Tests required:** key-parity check script green across 15 files (re-run the audit's diff method); XML well-formed ×15; CI green. Parity results recorded in the change report as the **updated localization parity report** deliverable.

---

## Phase 7 — Reliability & performance (risk: LOW)

**Files:** `PairingRepo.kt`, `ui/tracking/TrackingMap.kt` (lifecycle/offline hardening), `ui/tracking/TrackingTab.kt`.

**Behavior:**
- `watchRelationships` gains `.limit(50)` (safety cap; harmless at family scale).
- Map: correct `onPause/onResume` lifecycle, tile-failure fallback message, no unnecessary `invalidate()` (recomposition discipline — markers updated only on data change), permission-revoked-while-open handling.
- TrackingTab error branch (if not already in Phase 1) + slow-network behavior of history/places screens (loading skeletons, honest timeouts).
- Re-verify: no new listeners/polling introduced by Phases 1–6 (grep census recorded in worklog).

**Tests required:** existing suite green; CI green.

---

## Phase 8 — Final verification & deliverables (risk: none — evidence only)

**Outputs:** `docs/USABILITY_COMPLETION_CHANGE_REPORT.md` (phase-by-phase: files, reasons, tests + results, known limitations, next steps), updated test inventory, updated localization parity report, **Owner's manual two-phone checklist** (map, places, history, scope picker, notifications, large font, dark mode, bn/en, offline) — screenshots are Owner-captured (sandbox cannot render; honesty ladder §15 of the audit). Version bump + worklog final entry. CI green on the branch tip. **No auto-merge.**

---

## Acceptance-criteria mapping (master prompt → plan)

| Criterion | Covered by |
|---|---|
| First-time user understands main features | Phases 1–3 (labels, one primary action, progressive disclosure, plain-language scope explanations) |
| Home/Family/Tracking/Settings distinct purposes | Verified already true; Tracking gains its real purpose in Phase 2 |
| Tracking contains a real map experience | Phase 2 |
| Places & history no longer dead ends | Phase 3 |
| Remote support understandable, consent explicit | Verified (audit §3/§5); Phase 4 polish + proposal |
| Every notification opens a useful destination | Phases 1 (FGS deep link) + 3 (place-alert) + 5 (sweep) |
| Loading/success/failure feedback on important actions | Phase 1 (TrackingTab error), 2 (map states), 3 (CRUD confirmations) |
| bn + en layouts correct | Phase 6 + existing discipline (0 hardcoded literals in ui/) |
| Backend & security contracts intact | Standing rule 5; zero rules delta (audit §10) |
| No new listeners/polling | Standing rule 6 + Phase 7 census |
| Tests & CI pass | Standing rule 8; every phase gated on PR checks |
| Limitations documented honestly | Phase 8 change report + honesty ladder |
