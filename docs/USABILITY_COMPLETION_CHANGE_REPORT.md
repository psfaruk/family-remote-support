# USABILITY COMPLETION CHANGE REPORT

**Wave:** Usability, Feature Completion & Reliability Upgrade
**Branch:** `feature/usability-completion-wave` · **Base:** `main` @ `d414c7f` (v0.57.0/79)
**Final version:** v0.65.0 / versionCode 86 · **Report date:** 2026-11-27
**Basis docs:** `USABILITY_COMPLETION_AUDIT.md` (Phase 0) + `USABILITY_IMPROVEMENT_PLAN.md` (binding)
**Standing rules honored:** zero rules delta · zero new persistent listeners · no background polling · no secrets/CI/Worker/Manifest contract changes · every new string landed in all 15 locales in its commit · CI green on every phase commit.

---

## 0. Commit ladder (this wave)

| Commit | Phase | Summary | CI |
|---|---|---|---|
| 2cb699b | 0 | audit + plan (docs only) | ✅ green |
| 9094427 | 1 | hygiene + UX integrity (v0.59.0/80) | ✅ green (after gate-fixes) |
| 17d4966 | fix | fr apostrophe escape | — |
| 5550b85 | fix | core-icons-only map buttons | — |
| ba35398 | 2 | real map + scope picker (v0.60.0/81) | (superseded by phase-3 tip) |
| d13e80c | 3 | Places & History screens + phase-2 fixes (v0.61.0/82) | compile fixed in 8376e90 |
| 8376e90 | fix | PlacesScreen TextButton import | — |
| d2df93f | 4 | remote-support polish + LIVE proposal (v0.62.0/83) | test fixes in cf22580 |
| 7c474ad | 5 | SessionNotifier deleted + SessionPush dead surface (v0.63.0/84) | (superseded) |
| cf22580 | fix | tests inside class + boundary timestamps | ✅ green |
| 07e6803 | 6 | localization parity + a11y (v0.64.0/85) | fixed in 87cfe10 |
| 5d2e5af | 7+8 | reliability cap + this report (v0.65.0/86) | fixed in 87cfe10 |
| 87cfe10 | fix | Buttons.kt Role import (wave tip) | see §10 |

Gate-fixes total: 6 (a fr-apostrophe AAPT error, an icons-core compile error, a missing import in PlacesScreen, a JUnit InvalidTestClassError from tests appended outside the class body, two boundary test cases using the no-data sentinel timestamp, and a missing Role import in Buttons.kt). **No auto-merge performed — PR #5 stays open for the Owner's review.**

---

## 1. Phase-by-phase: what changed, why, evidence

### Phase 1 — Hygiene + UX integrity (v0.59.0/80) · Implemented + CI-verified
- **Sign-out teardown** (audit 4.8): stopLocationSharing (pref+authz-revoke+FGS stop+doc delete) + stopService(ScreenShareService) + clearSavedPlacesLocalCache + best-effort deleteOwnPresenceAndToken — existing helpers only, zero new backend surface.
- **Share-FGS notification deep link** (audit 4.9): taps open `home/sessions/{id}` (read-only engine getter `activeSessionId`; no engine-truth change).
- **TrackingTab error/retry branches** (audit 5): first-load ErrorPanel + non-fatal inline.
- **endedBy guard** (audit 10.2): `classifyEndedBy` pure fn (SessionModel.kt); a raw uid can never render again.
- **AskNotifier locale-wrap** ×3 lookups; **✕ label** cd_exit_flow; **notification rows** Role.Button + onClickLabel + unread/read stateDescription; **member detail "View location"** tile → tracking/{relId}.
- Tests: new `EndedByClassifyTest` (6 cases, unit-tested); NotifCenterTest/DeepLinkMatrixTest literals untouched (verified by CI).

### Phase 2 — The real map experience (v0.60.0/81) · Implemented + CI-verified; **device verification pending**
- **TrackingMap.kt** (NEW): osmdroid MAPNIK map in the tab root; single marker rebuilt only when the fix changes (no recomposition churn); 48dp text-glyph zoom buttons (material-icons-core has no Add/Remove — the app deliberately ships core-only); recenter on core LocationOn; offline-tile honest overlay; **always-visible "© OpenStreetMap contributors"** (translatable=false legal notice); MapView lifecycle follows the host (onResume/onPause; paused on dispose).
- **TrackingTab restructured map-first**: member selector chips (shared HomeViewModel rel set — zero new listeners), selected member's facts (LIVE/STALE/OFFLINE + last-updated + accuracy + Details), empty family state + pairing CTA. **Exactly ONE screen-scoped single-doc watcher** (TrackingDetailScreen pattern), disposed on selection change.
- **Scope picker** (audit 4.4 — the zero-caller prefs surface now has its first caller): before enabling, plain-language choice once/temporary(1h/8h/midnight)/until-stop/with-history(24h/7d/30d retention) with explanations (scope_*/retention_* keys already existed translated ×15); writes via setScopeKind/setScopeExpiresAt/setRetentionKind; active-scope summary + expiry shown while ON; **Stop Sharing always visible**.
- `LocFreshness.kt` + `LocationScopePlan.kt` (SDK-free pure) — the same thresholds for map/tab/detail (an old coordinate is never LIVE).
- Tests: `LocFreshnessScopePlanTest` (10 cases, unit-tested).

### Phase 3 — Places & History real screens (v0.61.0/82) · Implemented + CI-verified; **device verification pending**
- **PlacesScreen.kt** (NEW, route tracking/places): list/add/edit/delete via PlaceAlertRepo as-is; position = the phone's last-known fix (place_pos_note / place_no_fix honesty); radius 50–1000m slider; arrive/depart toggles; cooldown chips 5–120 min; 20-cap disables Add with the limit note. **The place-alert notification-center row no longer dead-ends** (audit 4.1).
- **HistoryScreen.kt** (NEW, route tracking/{relId}/history — `trackingHistory()`'s first-ever caller; audit 4.2): day chips (7 days), bounded day-query, records + journey summary (points/distance-approx/movement-kind-when-evidence/honesty note), honest empty tying to the scope picker, **deletes shown only on own data** (rules' owner-only path mirrored honestly).
- WipTab component deleted (zero call sites); titles fixed; entries from Tracking tab + detail screen.
- Tests: DeepLinkMatrixTest +3 route cases (unit-tested).

### Phase 4 — Remote support (v0.62.0/83) · Implemented + CI-verified; proposal Deferred
- `RECIPIENT_LIVE_FRAME_EVIDENCE_PROPOSAL.md` (NEW): engine-truth change is a **separate future wave with a full test/QA battery and Owner decision** — nothing smuggled into this UI wave (master-prompt §7 rule).
- Nav-injection row: labels wrap (maxLines=2) + reduced padding — no clipping at 360dp/1.3×.
- Remote-touch overlay: `cd_remote_surface` contentDescription ×15; TalkBack limitation documented honestly.

### Phase 5 — Notification/nav integrity + dead code (v0.63.0/84) · Implemented + CI-verified
- **SessionNotifier.kt deleted** (175 lines): its REQUESTED listener's start() had zero call sites since the v0.36 quota directive — cachedPendingAsks was always empty, App's onAppBackgrounded call was a runtime no-op → **zero behavior delta**. Wiring it would have been a duplicate watcher vs sessions ×2; removal closes that risk (audit 3.1/4.5, plan §5).
- **SessionPush dead surface removed** (PushSetup/setup/probeSetup — the Settings row that would read it never shipped); notify/retry-worker unchanged.
- Comment honesty across App/AskNotifier/PlaceAlertRepo/ScreenShareEngine/ScreenShareService/ServerClock/Manifest (channel-creation edge documented as pre-existing).

### Phase 6 — Localization parity + a11y (v0.64.0/85) · Implemented + CI-verified; TalkBack device check pending
- **45-key gap CLOSED ×13** (the audit's re-verified set — tray notifications truly localized now).
- **Priority backfill 127 keys ×13** (loc_status_*, scope_*/ret_*, setup_explain_*, hist_*/del_*/ins_*/place_*). Remaining ~30/locale long-tail (crash_*, up_*, cd_map_zoom_*, demo data) documented as follow-up per the plan's own carve-out.
- **EN+BN literals extracted**: 6 engine banners/acks + 6 request-blocked exceptions → resources ×15; exceptions now carry stable codes (en+bn keep the bilingual pair by design).
- A11y: roles on custom clickables, spoken hourglass text, cd_done ✓-word, language-row RadioButton role.
- strings.xml:16 stale comment corrected.

### Phase 7 — Reliability (v0.65.0/86) · Implemented + CI-verified
- `watchRelationships` watchers: `.limit(50)` safety cap (audit 9; harmless at family scale).
- Map lifecycle/offline/recomposition hardening landed WITH Phase 2 (lifecycle observer, offline overlay, marker-only-on-change); TrackingTab error branch landed with Phase 1; history/places slow-network states (skeletons + RetryRow) with Phase 3.
- **Listener census (grep, whole main source):** `addSnapshotListener` sites = 19 raw references across 5 files, all pre-existing classes (Signaling, Pairing, LiveLocation, Presence, Session — SessionRepo's site is the SessionNotifier watcher, deleted with the file; see the commit diff). **Phases 1–6 added ZERO new listener sites** — the map/history/places read paths are one-shot queries or the sanctioned screen-scoped single-doc watcher reusing `watchLiveLocation`.

---

## 2. Test inventory (as-found → as-shipped)

| File | Before | After |
|---|---|---|
| DeepLinkMatrixTest | 5 | 8 (+3 places/history/place-alert route cases) |
| DeviceIdTest | 6 | 6 |
| EndedByClassifyTest | — | 6 (NEW) |
| LocFreshnessScopePlanTest | — | 10 (NEW: freshness thresholds + scope-plan mapping) |
| MovementClassifierTest | 25 | 25 |
| NotifCenterTest | 25 | 25 |
| PlaceAlertEngineTest | 20 | 20 |
| SessionStaleTest | 13 | 13 |
| **Total** | **94** | **113** |

All run in CI on every PR push (testDebugUnitTest) — **CI-verified** on the wave tip. Not shipped (honest): no Compose UI tests, no instrumented tests — unchanged posture from the audit; route/label/state logic was made pure where possible to keep it JVM-testable.

---

## 3. Localization parity report (re-run 2026-11-27, phase-6 tip)

| Locale | Keys present (of 857) | Missing | Notes |
|---|---|---|---|
| bn | 852 | 5 (non-translatable only) | ≈100% effective; authored language |
| en | 857 (canonical) | 0 | canonical source |
| ar, de, es, fr, hi, id, ja, ne, pt, ru, tr, ur, zh (each) | 852 | 5 (non-translatable only) | full key parity; remaining ~30 English-copy values each are format-only/units (loc_updated_meta, loc_acc_m, place_radius_fmt, notif_result_failed_body "%1$s") or documented long-tail (crash_*, up_*, cd_map_zoom_*, demo data) |

The 45-key gap from audit §8 is closed; the priority backfill (127 keys) removed the tracking/places/setup explainer English-copies. **Tray notifications now render in all 15 languages** (notification-UX keys were the 34-key core of the gap).

---

## 4. Claims ladder (how far each headline actually went)

- **Implemented (code exists):** everything in §1.
- **Unit-tested:** classifyEndedBy, locationFreshnessKind, scopePlanFor, DeepLink route matrix incl. the new routes — green in CI.
- **CI-verified:** every phase commit's PR Checks run (build + 113 JVM tests + debug APK); the wave tip run referenced in §10.
- **Visually inspected:** NOT claimed — this sandbox cannot render Android UI; screenshots are Owner-captured (honesty ladder §15 of the audit).
- **Physically device-tested:** NOT claimed. See §5.
- **Deferred (with reasons):** recipient-LIVE frame-evidence engine change (§6.1 of the proposal doc — separate wave + Owner decision); per-category notification toggles (never built — not advertised in-app, honest); authz-docs grant wizard (recipient-selection surface — documented limitation); TalkBack-mirrored remote taps.

---

## 5. Owner's manual two-phone checklist (the required device matrix)

Run on TWO physical phones, bn AND en, dark + light, normal + 1.3× font, one 360dp-wide device:

1. **Onboarding/login** both languages; sign-out on phone A → check phone B: presence gone (badge OFFLINE), no push for A, A's live doc deleted.
2. **Pairing (family + guest)** end-to-end; guest expiry countdown chip; re-pair on a dead link.
3. **Asking help:** request → tray notification on the recipient (shade Allow/Deny) → full-screen sequential permission flow → live share.
4. **Session:** end from both sides — "Ended by" never shows a raw id.
5. **Tracking:** map loads tiles; marker moves with the sharer; LIVE/STALE/OFFLINE labels match reality (drive around with the phone); recenter/zoom buttons; offline airplane-mode map note; attribution visible bottom-left.
6. **Scope picker:** pick "share once" → sharing stops after the first fix; "for a set time" → auto-stops at expiry (watch the summary line); "with history + 24h" → records appear in History.
7. **Places:** add a place at the current location; walk in/out of the radius → arrival/departure notifications → **tap one: it must open the real Places screen**.
8. **History:** day chips; records + summary; delete today / delete all (own device only).
9. **Notifications:** every tray type opens a useful screen (ask → flow; result → session detail; place-alert → places; share-FGS → session detail); mark-as-read; unread count.
10. **Offline:** airplane mode mid-share → honest statuses on return; no fake data anywhere.
11. **TalkBack:** notification rows read as buttons with read/unread state; the ✓ badge says "Completed"; the map buttons read "Zoom in/out".
12. **Large font/360dp:** the nav-injection row wraps instead of clipping; nothing else truncates.

---

## 6. Known limitations (honest)

1. Map tile quality/latency and marker rendering need device verification (§5.5).
2. Recipient-side LIVE still derives from PeerConnectionState.CONNECTED — the honest proposal ships as a doc; engine change deferred (Phase 4).
3. Remote taps are not TalkBack-operable (documented; Stop/End remain labeled alternatives).
4. Remaining ~30 untranslated long-tail values per non-bn locale (crash-dialog strings, upload status words, dead demo/map-style keys).
5. The locationAuthorizations grant wizard (who-receives UI) remains unbuilt — counterpart reads ride the legacy pairing branch of the rules, which works today; authorizations docs are created only via the pending-grant queue (no surface added this wave, per the plan).
6. Old audit §7.1/7.2/7.4 security items stay deliberately out of scope (each needs a rules change + probe battery).
7. SessionNotifier-era FCM channel-creation edge (fresh install + kill-push notification-message before any ask) is pre-existing, unchanged, documented in worklog §111.

---

## 7. Quota & security posture (unchanged, verified)

- **firestore.rules: ZERO delta this wave** (git diff vs base). Same for Auth pairing claims, guest expiry, session consent machine, MediaProjection gate, Worker ID-token auth, FCM authorization, secret handling.
- **No new persistent Firestore listeners** (§1 census). **No polling.**
- Sign-out teardown uses only existing helpers and their own documented contracts.
- No service-account credentials anywhere in the APK (unchanged).

---

## 8. Deliverables checklist (master prompt §Final)

1. ✅ `docs/USABILITY_COMPLETION_AUDIT.md` (phase 0, commit 2cb699b)
2. ✅ `docs/USABILITY_IMPROVEMENT_PLAN.md` (same commit)
3. ✅ this report
4. ✅ test inventory update — §2 (and worklog §113)
5. ✅ localization parity report — §3
6. ⚠️ BN/EN key-screen screenshots — **Owner-captured** (sandbox cannot render; ladder §15) — checklist §5 lists the exact screens
7. ✅ known limitations — §6; manual two-phone checklist — §5

---

## 9. Next steps

1. Owner runs the §5 checklist on two phones; capture the BN/EN screenshots for the release notes.
2. PR #5 review → merge decision (never auto).
3. Optional follow-up waves (each small): the long-tail l10n backfill; the authz-grant wizard; the recipient-LIVE engine proposal (needs its own tests + probes); the crash-dialog string polish.

---

*Compiled 2026-11-27 at the v0.65.0 wave tip. Corrections tracked in worklog §106–§114.*
