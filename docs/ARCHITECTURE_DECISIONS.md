# ARCHITECTURE DECISIONS — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** ADR format: Decision · Context · Alternatives · Devil's-advocate counter · What would reverse it. Each ADR is numbered for reference across the doc set.

**ADR-01 — Backend: Option C (Firestore + rules + authoritative Transition Worker).**
Context: 10-criteria comparison (`NEW_BACKEND_ARCHITECTURE.md` §1); audit found gaps rules cannot express (B1, B3–B6, B11, B13). Alternatives: A (pure Firebase — leaves B1/B13 unfixable), B (modular backend — destroys realtime/quota substrate, fixed hosting cost, 1/10 on migration). Devil's advocate: every Worker endpoint is new attack surface; worker outage now blocks pairing claims (mitigated: pairing needs network anyway; health check + client retry). Reverses if: the family-scale assumptions break (thousands of members per user) or Cloudflare pricing changes — then a dedicated service tier reopens.

**ADR-02 — The Worker Doctrine: "only what rules cannot express."**
Context: `NEW_BACKEND_ARCHITECTURE.md` §1. Alternatives: all-writes-through-Worker (rejected: adds latency + new failure mode to the consent path with no audit-verified gap in rules fences) and pure-rules (rejected: B1/B13 impossible). Devil's advocate: a split authority model is harder to explain than either extreme; mitigation = transition contracts table (frozen Phase 1) is the explanation. Reverses if: a rules-only mechanism for hash-verified claims emerges (none exists today in CEL).

**ADR-03 — Keep the 4-tab IA (Home·Family·Location·Settings + bell).**
Context: audit §5; every candidate 6-tab destination is ≤1 tap away. Alternatives: 5–6 tabs (rejected: target size for elders; no feature gains reachability). Devil's advocate: no Support tab means support is only reachable via Home/member context — exactly the design intent (support is a journey, not a browsing destination). Reverses if: usage shows helpers opening "support history" directly and repeatedly.

**ADR-04 — Add onboarding (welcome + role emphasis).**
Context: F1 (no first-launch guidance; empty-Home landing). Role choice sets emphasis + density only, NEVER permissions. Devil's advocate: 3 extra taps once; the alternative (empty Home) is worse for the mission. Reverses if: first-session completion telemetry shows drop-off at the role screen.

**ADR-05 — Visual identity: Concept B "Morning Light" + two density tiers.**
Context: 3 concepts specified (`NEW_UI_DESIGN_SYSTEM.md`); B is the only direction whose failure mode is benign for the elder persona. Devil's advocate: warm palette less "tech-premium"; two tiers could drift. Mitigations: single token set, tier = type/target scale + primary-action count only, PR review rule. Reverses if: the Owner prefers the Premium Hub aesthetic — A is fully specified as a drop-in alternative (component APIs identical).

**ADR-06 — Activate the Worker cron (sweep 15 min, purge 6 h).**
Context: B5/B6/B11 (lazy flips, dormant safety net). Devil's advocate: cron adds background writes (quota); measured: ≤4 sessions + ≤200 history deletes per pass, worst case a few hundred writes/day for a family fleet — inside free tier. Reverses if: quota telemetry contradicts the estimate.

**ADR-07 — Pairing claim moves to Worker with two-window rules cutover.**
Context: B1 (raw token world-readable to any signed-in user; ~59.5-bit effective security). Devil's advocate: Window 1 keeps the exposure ≤30 days; mixed-version families must work mid-window (tested in P7 checklist). Reverses if: cutover shows compat breakage — W1 rules re-deploy is the rollback.

**ADR-08 — Workflow "engine" = small pure `WorkflowValidator`, not a coordinator layer.**
Context: Master Prompt Part 7 demands central gating; audit shows the backend already owns state and `goRoute` already owns route discipline — a big coordinator would duplicate HomeViewModel truth. Devil's advocate: less than the prompt literally sketches; the reduced form satisfies every invariant (validated deep links, no arbitrary jumps, resume-correct flows) without a new god-object. Reverses if: workflows multiply (e.g., multi-step onboarding branching) beyond validator-table expressiveness.

**ADR-09 — Accept `config` exposure to signed-in users (TURN creds, Worker URL).**
Context: B2; rules cannot distinguish "trusted project user" from any authenticated user without App Check. Devil's advocate: an in-project attacker can burn TURN quota. Mitigations: TURN creds are time-scoped (TURN REST semantics), quota is the practical loss. Deferred: Firebase App Check (would break pre-vN clients; revisit after W2 — recorded as an open decision with a migration plan owed at that time).

**ADR-10 — Do NOT rewrite the WebRTC engine, Accessibility service, or geofence engine.**
Context: Master Prompt rule 11; audit finds them sound (epoch-gated cmds, hysteresis, cooldown). The only engine-adjacent change is the service-tier `SessionWatchdog` (B4). Devil's advocate: recipient-LIVE remains frame-unverified (proposal doc exists) — kept as a documented known limitation, not smuggled in here. Reverses if: the Owner approves that proposal separately.

**ADR-11 — Retire `users/{uid}/devices` rules (vestigial).**
Context: B8 (no writer). Docs remain unread (zero risk); a later hardening pass removes the match block. Devil's advocate: future device-registry need — the collection can be reactivated with the same shape; retiring rules ≠ deleting history.

**ADR-12 — Defer `activityEvents` server collection.**
Context: local NotificationsLog is the activity feed; a server audit trail costs writes per event (quota) and duplicates session docs as sources. Devil's advocate: cross-device notification history is genuinely missing (a helper's second phone doesn't see the log) — recorded as a Phase 12+ option with its own quota budget, not silently dropped.

**ADR-13 — Account deletion: 24 h grace marker + Worker cascade + honest counterpart states.**
Context: B13 + Play policy; relationships become REVOKED (visible), own docs cascade-deleted. Devil's advocate: grace window annoys determined users (mitigated: honest messaging); cascade is irreversible post-grace (staged manifest + resumable). Reverses if: regulator/Play guidance demands faster hard-deletion.

**ADR-14 — Keep route strings stable; onboarding is the only addition.**
Context: deep-link matrix + old notification log entries keep resolving; zero dead-end regression risk. Devil's advocate: cleaner naming would rename `home/sessions`→`activity`… rejected as churn with real compat cost.

**ADR-15 — Unpushed wave branch = the v2 baseline; merge before Phase 1.**
Context: verified: wave @ `a6a54cf` (13 commits, complete) is local-only; remote shows no branch; push credentials are gone (old PAT must be revoked — it was exposed in chat history). Devil's advocate: could rebase v2 onto `main` and let the wave die — rejected: it would discard 5,749 lines of completed, CI-green fixes the audit built on. Reverses if: the Owner prefers discarding the wave; then the audit deltas must be re-verified.

**Open decisions for the Owner (no silent defaults):** (1) approve Option C + the Worker doctrine; (2) choose design concept B (or A as drop-in); (3) approve the two-window pairing cutover timing (30-day clock vs adoption threshold); (4) approve cron activation; (5) decide App Check deferral; (6) confirm the wave-branch merge order; (7) approve the roadmap order or re-prioritize phases.
