# NEW PRODUCT ARCHITECTURE — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook). No code, rules, or infrastructure changes have been made.**
> Companion docs: `CURRENT_STATE_AUDIT.md` (verified baseline), `NEW_BACKEND_ARCHITECTURE.md`, `NEW_DATABASE_SCHEMA.md`, `WORKFLOW_STATE_MACHINES.md`, `MASTER_USER_JOURNEYS.md`, `NEW_FRONTEND_INFORMATION_ARCHITECTURE.md`, `NEW_UI_DESIGN_SYSTEM.md`.

## 1. Product vision

A two-sided safety product for families: an **elderly or low-tech "supported" person** keeps one app that is easy to open and understand, and a **"supporter" (family member or temporary guest)** can — only with explicit, per-instance consent — view their screen, guide them by remote touch, see where they are, and be alerted when they arrive at or leave important places.

The product promise: *"You are never more than one honest screen away from your family — and nothing happens without you knowing it."*

Three non-negotiable product principles (all already true of v0.65 and preserved):
1. **Backend state is the truth; the UI is a mirror.** The app renders what Firestore/rules say, never what a button implies.
2. **Consent is explicit and per-instance.** Pairing grants identity, never access. Every screen-share session, every location scope, is separately granted and can be stopped in one visible action.
3. **Quota discipline.** Shared listeners, bounded reads, no polling where a listener exists. A family app must live inside Firebase's free tier forever.

## 2. Roles and personas

| Role | Who | Primary jobs | Key screens |
|---|---|---|---|
| Supported person (recipient/owner) | Elderly parent, low tech, Bangla-first | Accept help, share screen for one session, share location under an explicit scope, see what is being shared, stop everything | Home, Session Flow, Tracking "My Sharing", Places |
| Supporter (helper, family) | Adult child, mixed tech | Ask for help, watch + guide, see family locations, manage members and guests | Home, Family, Member Detail, Tracking map, Notifications |
| Guest (temporary helper) | Neighbor, clinic staff | Same as supporter but within a server-enforced ≤2 h relationship window, helper-direction only | Home, Family (dimmed row), Session Flow |
| No role exists for anonymous users | — | Unauthenticated users never see data | AuthGate |

Role is a **relationship property, not an account property**: the same account can be helper in one relationship and recipient in another (family links are two-way since v0.54). Onboarding asks "Who will you mostly be?" only to set the *Home emphasis* and *typography density* — never to change what is allowed (see `MASTER_USER_JOURNEYS.md` §1).

## 3. Feature scope

**In scope (canonical homes — details in `NEW_FRONTEND_INFORMATION_ARCHITECTURE.md`):**
- Onboarding: welcome → role emphasis → sign-in → guided first pairing (NEW).
- Family: pair a phone (family or guest), member detail, revoke, guest removal/expiry, re-pair.
- Support: ask → recipient consent → sequential permission flow → live session (screen share + remote touch) → honest end; both-direction asking on family links.
- Location: owner grant + scope/retention picker, live map, history (bounded), places with arrival/departure alerts.
- Notifications: local-first center, deep links into the exact next step; FCM push for session asks/answers.
- Settings: account (incl. **account deletion — NEW**), devices, privacy, language, appearance.
- Reliability: zombie sweeps, guest expiry flips, retention sweeps (server cron), session watchdog stopping capture at expiry.

**Explicitly out of scope (non-goals):**
- Background location or any permission the current matrix does not already have (`ANDROID_PERMISSION_MATRIX.md`).
- Audio/video calls, multi-party sessions (1 helper ↔ 1 recipient per session, as the WebRTC engine is built).
- Rewriting the WebRTC engine, the Accessibility service, or the geofence engine (audit found them sound; see ADR-10).
- Server-side analytics profiles, ads, or any new data collection about family members beyond what the listed features require.
- Microservices, a second database, or any backend that adds fixed monthly cost (Option B rejected — `NEW_BACKEND_ARCHITECTURE.md` §2).

## 4. System boundaries

```
[Android app]  ⇄  [Firestore + rules]  ⇄  [Cloudflare Worker (trust tier)]  ⇄  [FCM]
     ↕ osmdroid tiles, WebRTC media (peer-to-peer), Android FGS + Accessibility
```

- **Identity:** Firebase Auth (Google + email). The Worker never authenticates anybody itself; it verifies Firebase ID tokens and re-checks state server-side.
- **System of record:** Firestore. All sensitive state lives in documents the rules guard.
- **Trust tier:** the Cloudflare Worker is the only place where transitions **rules cannot express** happen: pairing claim (removes the world-readable token exposure, B1), time-based flips (guest EXPIRED, session zombie sweep, retention sweep — B5/B6/B11), account deletion cascade (B13), rate-limited push with cross-tier idempotency (already true for `/notify`).
- **Media:** WebRTC peer connection with Firestore signaling; TURN credentials from `config` (exposure accepted + documented — B2, ADR-09).
- **Local-only truth:** notification log, nicknames, language/theme prefs, movement-derived journey summaries. These are never treated as authority.

## 5. What changes at product level vs v0.65 (summary)

| Area | Decision | Why (audit ref) |
|---|---|---|
| Onboarding | ADD a real first-launch journey | F1 |
| Pairing claim | MOVE to Worker (hash-only storage) | B1 |
| Session push bookkeeping | MOVE Worker fields out of the client schema (`supportSessions/{id}/delivery`) | B3 |
| Capture stop at expiry | ADD session-doc watchdog in the service (not the engine) | B4 |
| Guest expiry / zombies / retention | ACTIVATE the Worker cron + endpoints | B5, B6, B11 |
| Account lifecycle | ADD deletion with cascade | B13 |
| Live surfaces | CONSOLIDATE to ONE `SessionLiveSurface` used by 3 hosts | F3 |
| Location watcher | CONSOLIDATE to ONE `LiveLocationWatcher` composable | F2 |
| Settings duplication | REMOVE duplicated embeds; link, don't re-implement | F7 |
| Visual design | REPLACE Clear Skies with a new senior-first system (3 concepts proposed) | Owner directive |
| Nav structure | KEEP 4 tabs + bell (audit shows it is right-sized) | audit §5 |

## 6. Success criteria (product level)

1. A first-time elder completes sign-in → pairing → "my family can see me" with zero help, in Bangla, on the first device.
2. Every state a user can be in has a visible next action or an honest terminal explanation; no dead ends (deep-link matrix stays green).
3. All consent facts (who sees what, until when) are on-screen at the moment consent is given.
4. Two-device manual checklist passes (CI green is necessary, not sufficient — `TEST_PLAN.md` doctrine).
5. Zero regressions in the rules probe suites; quota budget unchanged or reduced.

## 7. Devil's advocate (standing objections, answered)

- *"You are adding onboarding — the Owner never asked for it before."* The Master Prompt Part 5.1 explicitly designs an installation journey; the audit (F1) shows a brand-new user lands on an empty Home. This is the single largest usability gap for the stated mission (elderly first users).
- *"Moving pairing to the Worker adds a network dependency to pairing."* True; pairing without the Worker fails. Mitigation: the QR code itself carries the code+token, and the claim is one POST; failure paths show an honest retry. The alternative (world-readable raw token) is a real vulnerability (B1), and the QR already implies both devices are online (they are pairing through Firestore either way).
- *"Account deletion may delete data the family still needs."* Family relationships are bilateral; deletion cascades only the user's OWN docs and ENDS/EXPIRES sessions touching them; counterpart copies of shared facts (their own relationship doc side) are handled per `MIGRATION_AND_COMPATIBILITY_PLAN.md` §6.
