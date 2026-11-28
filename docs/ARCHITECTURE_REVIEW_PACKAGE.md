# ARCHITECTURE REVIEW PACKAGE — Family Remote Support v2

> **Status: APPROVED (2026-11-28, Owner: "Yes continue — সব গুলো phase complete করো" — D1–D7 approved as recommended). Implementation phases 1–13 are in progress on `feature/v2-implementation`.**
> **At submission (2026-11-27): nothing had been implemented.** The planning effort lived in documentation on `feature/new-architecture-plan` (2 commits, docs + worklog only) with zero changes to application code, `firestore.rules`, `cloudflare/killpush-worker.js`, `wrangler.toml`, schemas, CI, or infrastructure — the FINAL APPROVAL GATE was intact.

---

## 1. Package contents (14 documents, 18 Mermaid diagrams)

| # | Document | What it is (one line) | Diagrams |
|---|---|---|---|
| 0 | `CURRENT_STATE_AUDIT.md` | Verified baseline: repo state, system inventory, **22-row feature→backend traceability matrix**, 30 line-cited problems (F1–F12 / B1–B13 / Q1–Q5), what must not break | — |
| 1 | `NEW_PRODUCT_ARCHITECTURE.md` | Vision, personas/roles, in/out scope, system boundaries, product-level change table, success criteria | — |
| 2 | `NEW_BACKEND_ARCHITECTURE.md` | Option A/B/C scored decision → **Option C**; Worker Doctrine; **20-module map**; 5 endpoints; error codes | 2 |
| 3 | `NEW_DATABASE_SCHEMA.md` | Per-collection specs (ID/RW/retention/delete/index/mode), ER diagram, access matrix, index plan | 1 |
| 4 | `WORKFLOW_STATE_MACHINES.md` | 6 machines (pairing, relationship, session, location, place, notification) + transition contracts T1–T6 + constants table | 6 |
| 5 | `MASTER_USER_JOURNEYS.md` | 8 journeys, M/O steps, permission timing, interruption/resume, failure destinations, notification matrix | 7 |
| 6 | `NEW_FRONTEND_INFORMATION_ARCHITECTURE.md` | 4-tab IA decision, nav tree, feature placement matrix, 18 screen specs, WorkflowValidator, state-flow table | 1 |
| 7 | `FRONTEND_BACKEND_MAPPING.md` | Action contract table (every UI action → repo → op → authorization → destination), red lines, write-path sequence | 1 |
| 8 | `NEW_UI_DESIGN_SYSTEM.md` | 3 concepts (A Premium Hub / B Morning Light / C Support Center) → **B + density tiers**; tokens; anti-patterns; RTL/l10n contracts | — |
| 9 | `MIGRATION_AND_COMPATIBILITY_PLAN.md` | Additive-only deltas, two-window pairing cutover, rollback per step, deletion cascade semantics, in-flight branch disposition | — |
| 10 | `IMPLEMENTATION_ROADMAP.md` | Pre-flight P0.1–P0.3 + Phases 1–13, each with scope/files/tests/device-checklist/risk/rollback | — |
| 11 | `ARCHITECTURE_DECISIONS.md` | 15 ADRs, each with alternatives, devil's-advocate counter, reversal condition | — |
| 12 | **This document** | The submission: decisions requested + approval protocol | — |

Every document carries its own Devil's-Advocate section; every claim is either line-cited against the code (audit) or explicitly marked `[as-is]` vs `[target]`.

## 2. Executive summary of the proposed architecture (v2)

**Backend: Option C — "Firestore + rules + authoritative Transition Worker."** Rules stay the final authority for every client-writable path; the Worker gains exactly what rules cannot express: `/claim` (pairing secret verification — closes the world-readable-token hole B1), `/sweep` (guest-expiry + zombie-session flips — B5/B11), `/purge` (expired history actually deleted — B6), `/deleteAccount` (grace + cascade — B13), and push bookkeeping moves off the session doc into a `delivery` subcollection (B3). No new infrastructure: the existing Worker, existing secrets, existing deployment.

**Frontend: keep the proven 4-tab skeleton, finish it.** Onboarding layer added (welcome → role emphasis, zero permissions asked); ONE `SessionLiveSurface` and ONE `LiveLocationWatcher` replace the duplicated/triplicated live surfaces; a small pure `WorkflowValidator` gates deep links and route jumps; Settings stops re-implementing other tabs' jobs.

**Visual: Concept B "Morning Light"** — senior-first warm palette with automatic density tiers (senior default 18 sp body / 64 dp targets / one primary action per screen; standard tier for dense supporter screens), replacing the Clear Skies token set per the Owner's directive, on the existing component library (reskin, not rewrite).

**Recovery of the three "lazy" state flips and the safety net** (cron activation) are in; account deletion with 24 h grace ends the lifecycle gap; the WebRTC engine, Accessibility service, and geofence engine are deliberately untouched (ADR-10).

## 3. Decisions requested from the Owner (approval gate items)

From `ARCHITECTURE_DECISIONS.md` — no silent defaults will be taken on any of these:

| # | Decision | Recommended |
|---|---|---|
| D1 | Approve **Option C + Worker Doctrine** (ADR-01/02) | Yes |
| D2 | Visual identity: **Concept B Morning Light** (A is a fully-specified drop-in alternative) | B |
| D3 | Pairing cutover: **two-window plan, 30-day clock vs adoption threshold** (ADR-07) | 30-day clock |
| D4 | **Activate Worker cron** (sweep 15 min / purge 6 h — ADR-06) | Yes |
| D5 | **App Check deferral** (accepted `config` exposure — ADR-09) | Defer, revisit after W2 |
| D6 | **Baseline order**: push + merge `feature/usability-completion-wave` before Phase 1 (ADR-15) | Yes |
| D7 | **Roadmap order** as written, or re-prioritize phases | As written |

**Also required (operational, not architecture):** a fresh GitHub PAT (the previous one was exposed in chat history and must be revoked — it has not been usable to revoke from this sandbox; the Owner must revoke it at GitHub → Settings → Developer settings → Tokens). Without a PAT: no push, no PR #5 for the wave, no v2 branches.

## 4. Devil's Advocate — the case AGAINST approving this package as-is

Stated at package level (per-document counters live in each doc):

1. **"The Worker becomes a second authority you must reason about."** True and unavoidable — B1/B5/B6/B11/B13 cannot be expressed in CEL. The mitigation is the frozen transition-contract table (Phase 1) and worker-only writes confined to worker-only subcollections. Residual risk accepted: one more deployed component with secrets.
2. **"v2 is a large program (~30 effort units, 13 phases) for a family app."** The roadmap is strictly sequenced with rollback per phase; Phases 1–3 alone close every security delta. The Owner may approve a reduced scope (D7) — e.g. stop after Phase 9 — without breaking the architecture.
3. **"Two-window pairing cutover is the most complex compat machinery in the plan."** It exists only because mixed-version families must keep pairing. A single-window (break-old-clients) alternative exists and is simpler but violates the no-silent-breakage red line. If the Owner prefers, D3 can decide the adoption-threshold variant instead of the clock.
4. **"Morning Light discards the Clear Skies identity already shipped to real users."** Cost is real (re-learn, screenshot churn); the Owner's directive in this Master Prompt was explicit ("do not blindly reuse"). ADR-05 records Concept A as a drop-in if the Owner reverses.
5. **"Still no Compose UI / instrumented tests; two-device checklists remain manual."** Honest limitation of the test stack (pure-JVM-only discipline). The roadmap compensates but does not add UI-test infra; that is an open scope item, not smuggled in.

**What this package deliberately does NOT fix** (carried forward, no silent drops): recipient-LIVE frame-gating (separate proposal, owner decision), remote taps not TalkBack-operable, `config`/TURN exposure until App Check (D5), cross-device activity history (`activityEvents` deferred — ADR-12), l10n long-tail (~30 English-copy values per non-bn locale, Q4).

## 5. Claims ladder (what is proven vs proposed)

- **Verified (line-cited in the audit):** repository state (`main` `d414c7f` merged; wave `a6a54cf` local-unpushed), 22-row traceability, the 30 problems, the 113 JVM tests, 76/76 rules probes (historical), quota/listener census.
- **Designed, not built:** everything marked `[target]` — Worker endpoints, rules deltas, onboarding, Morning Light tokens, consolidations, deletion, validator. Zero lines of it exist in code.
- **Not claimed:** visual rendering of new tokens, TalkBack verification, device-level behavior of any target state. Those are Phase-gate device checklists by the Owner's phones, per `TEST_PLAN.md` doctrine: **CI green is necessary, never sufficient.**

## 6. Approval protocol — what approval unlocks

On approval (per D1–D7, with any modifications the Owner states):
1. **Pre-flight:** revoke old PAT + issue fresh PAT → push & merge `feature/usability-completion-wave` → Gradle wrapper commit → PR-checks trigger for v2 branches.
2. **Phase 1** (docs→contracts freeze + index script) begins the train; **Phase 2** (Worker + rules W1) is the only security-sensitive phase and ships with its full probe battery; phases follow the dependency order in `IMPLEMENTATION_ROADMAP.md`.
3. Until each phase's own gate passes (probes + CI + two-device checklist where named), no dependent phase starts. Rules deploys continue the byte-exact verification discipline; any negative-probe regression fails the phase.
4. Anything not approved stays a document. Rejection of any single ADR does not block the others unless dependency-noted.

**How to respond:** approve as recommended / approve with modifications (state the D1–D7 overrides) / reject specific items. Until an explicit approval is received, the FINAL APPROVAL GATE remains closed: no application code, no Firestore rules, no schema, no Worker, no infrastructure.
