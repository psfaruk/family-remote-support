# IMPLEMENTATION ROADMAP — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook). Nothing below has been started.** Phases follow the Master Prompt's dependency order, adjusted by the audit. Every phase carries: scope, files, dependencies, security risk, migration impact, test cases, acceptance criteria, rollback. Rule for every phase: **tests before and after; CI green is necessary but never sufficient; two-device manual checklist items are named per phase** (the Owner's phones — the same doctrine as `TEST_PLAN.md`).

## Pre-flight (before Phase 1)
P0.1 Push the unpushed `feature/usability-completion-wave` (needs a fresh PAT; the old one is treated as exposed/revoked) and merge it to main as the v2 baseline. P0.2 Commit the Gradle wrapper (audit Q3). P0.3 Add `android-pr-checks.yml` trigger for the new branch pattern.

## Phase 1 — Backend contracts & workflow definitions
Scope: `NEW_DATABASE_SCHEMA.md` field tables frozen; transition contracts (T1–T6) frozen; error-code table frozen; indexes verified/created (`supportSessions` (status,requestedAt), relationship role queries).
Files: docs + one Node index-creation script (repo pattern).
Tests: probe scripts updated with the NEW negative cases as *specs* (fail-red until Phase 2 deploys).
Acceptance: Owner signs off on the frozen contract tables. Rollback: docs only.

## Phase 2 — Worker trust tier (security deltas B1/B3/B5/B11)
Scope: `/claim` (+rate limits), `/sweep` activation + relationship EXPIRED flips, `/purge`, `/deleteAccount` (marker + cascade), `delivery` subcollection for `/notify`; rules: inviter-only invitation reads, claim two-window (W1), signal delete aud-scoped (B7), delivery read-only.
Files: `cloudflare/killpush-worker.js`, `wrangler.toml`, `firestore.rules`, probe scripts.
Tests: new probe battery (claim 401/410/409/429; delivery write-deny; signal delete deny; purge only invisible; deletion grace). Unit: none (server-side). CI: worker smoke via `/health`.
Security risk: MEDIUM (new endpoints) — mitigated by ID-token auth, rate limits, typed confirm + grace, staged manifest.
Migration impact: W1 window opens (see migration §3).
Acceptance: all probes pass byte-exact rules; health endpoint green; manual: pair two devices through `/claim`; revoke → counterpart sees REVOKED. Rollback: redeploy previous worker + rules (both tagged).

## Phase 3 — Client session watchdog + state honesty fixes
Scope: `SessionWatchdog` in `ScreenShareService` (observes session doc → stops capture at ENDED/EXPIRED — B4, engine untouched); EventBanner slot inside the flow (F8); presence map cleanup (F4); `retry()` granularity (F5); 1.2 s poll → event-driven permission checks (F11).
Files: `ScreenShareService.kt`, `SessionFlowScreen.kt`, `HomeViewModel.kt`.
Tests (JVM): watchdog state-decision unit tests (fake doc flips); existing 113 stay green.
Device checklist: expire a session mid-share with app backgrounded → projection stops (the B4 reproducer).
Risk: LOW (service-tier only). Migration: none. Rollback: revert commit.

## Phase 4 — Workflow foundation + design system swap
Scope: `WorkflowValidator` (pure, unit-tested) wired into `goRoute`/DeepLinks; navigation unchanged routes; Morning Light tokens + density tiers replace Clear Skies tokens (component APIs unchanged); Settings: language without `recreate()` flash (F9), Device tile → link (F7), `nav_add_device` string fix (F10); `MemberDetailScreen` file move to `ui/family/` (F6).
Files: `ui/nav/AppNav.kt`, `ui/Theme.kt`, `ui/components/*` (reskin), `ui/settings/SettingsTab.kt`, file moves.
Tests: WorkflowValidator matrix unit tests; DeepLinkMatrixTest extended (ENDED-session redirect case); l10n full-key parity for any new strings (15 locales).
Device checklist: screenshot pass BN/EN on both tiers; TalkBack pass on Home/Settings.
Risk: LOW. Migration: none. Rollback: token constants revert.

## Phase 5 — Onboarding
Scope: `onboarding/welcome`, `onboarding/role`, persistence flag, Home empty state with ONE action → guided pairing (journey §1).
Tests: resume/interruption unit tests (flag logic); l10n parity (~40 new strings ×15).
Device checklist: fresh install → Bangla onboarding → role → sign-in → Home; second run skips straight to Home.
Risk: LOW. Rollback: flag off → current behavior.

## Phase 6 — Family/device management + account lifecycle
Scope: member detail as the canonical access-management surface (grant wizard for location — closes the wave's deferred item); revoke typed-confirm; guest countdown honesty; **Settings → Delete account UI** (typed confirm → marker → explanation of 24 h grace).
Tests: grant-scope plan tests extended; deletion marker flow test.
Device checklist: full pairing → grant → revoke → delete-account-grace abort.
Risk: MEDIUM (deletion UX) — grace + manifest make it recoverable pre-cascade. Rollback: UI-only revert; Worker already tolerant of unused markers.

## Phase 7 — Pairing cutover to Worker claim (client side)
Scope: `PairingRepo.redeem` → `POST /claim` + new error codes + offline paths (journey §2 branches); `AddViewModel` FSM unchanged otherwise.
Tests: FSM tests with fake claim responses (410/409/429 paths).
Device checklist: mixed-version pairing (old APK + new APK) in W1; then W2 rules flip after adoption threshold.
Risk: MEDIUM (compat window) — two-window plan (migration §3). Rollback: W1 rules re-deploy.

## Phase 8 — Live surface consolidation (F2/F3)
Scope: ONE `SessionLiveSurface` (helper/recipient variants) consumed by Home, Session detail, Flow LIVE window; ONE `LiveLocationWatcher` composable for TrackingTab + TrackingDetail.
Tests: no logic moved — existing tests stay green; UI snapshot conventions documented (no Compose test infra — checklist instead).
Device checklist: live session on helper phone + recipient phone; map watch both entry points.
Risk: LOW-MEDIUM (UI refactor) — strictly mechanical merge. Rollback: revert.

## Phase 9 — Location: history/places/retention UX honesty
Scope: history entry point IFF WITH_HISTORY (hidden otherwise); retention labels; places deep-link highlight; purge verification surfaced (retention facts, not raw counts).
Tests: scope-plan tests; deep-link tests.
Device checklist: WITH_HISTORY journey end-to-end (grant → share → day read → expiry invisible → purged).
Risk: LOW.

## Phase 10 — Notifications & activity integrity
Scope: per-category toggles (deferred item), banner outside immersive suppression fixed in P3 already — here: local log retention cap, mark-read sync polish, guest-expiry event row.
Tests: NotifCenterTest extensions.
Risk: LOW.

## Phase 11 — Settings/privacy consolidation
Scope: privacy screen = live "what is being shared" list (authz + sessions + relationships reads only — no new listeners, render from HomeViewModel cache + one-shot reads), rules link, wizard links.
Risk: LOW.

## Phase 12 — Integration, migration & regression (full)
Scope: W2 rules decision (based on adoption telemetry if available, else 30-day clock); full probe battery; 113+ unit tests; both CI workflows; quota census (listeners per screen, reads per journey — must not exceed v0.65 numbers); l10n parity script all 15; full two-device manual checklist (ask/give/live/end; pairing family+guest; location scopes ×4; places arrive+depart; history day+delete; notification taps ×19; sign-out teardown; deletion grace).
Migration impact: W2 flip only. Rollback: W1 rules.

## Phase 13 — Release readiness
Scope: RELEASE_NOTES entry; versionName bump policy; Play data-safety form updated (deletion + purge semantics); the 12 architecture docs reconciled to as-built; worklog §"as-built" entry; known-limitations list refreshed (recipient-LIVE frame-gating remains a proposal; remote taps TalkBack operability remains open).

## Estimation (relative effort, 1 = small)
P1 1 · P2 5 · P3 2 · P4 3 · P5 2 · P6 3 · P7 3 · P8 3 · P9 2 · P10 1 · P11 1 · P12 4 · P13 1 — total ≈ 30 units. Sequencing is strictly dependent (2 → 7; 4 → 5; everything → 12).

## Devil's advocate
- *"Phase 2 does the riskiest thing first."* Deliberate: the security deltas are the point of v2, and doing them while scope is small (no UI churn yet) makes their probes and rollback cleanest. UI phases can then proceed without security debt.
- *"No Compose UI tests are added anywhere."* Honest constraint of the current test stack (pure JVM only, zero Android deps by design). The roadmap compensates with two-device checklists per phase and keeps ALL logic in pure JVM (Validator, FSMs, engines) where tests exist. Adding Robolectric/Compose-test infra is a separable proposal the Owner may append to Phase 12 if the tooling budget allows — recorded as an open decision, not silently skipped.
