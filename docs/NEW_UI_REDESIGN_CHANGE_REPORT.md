# NEW UI REDESIGN — COMPLETE CHANGE REPORT (Phases 0–8)

**Branch:** `feature/complete-ui-ux-redesign` · **PR:** #4 (draft) · **Base:** v0.57.0/79 (8ff50f9)
**Identity:** "Clear Skies" — deep-sky primary · soft-teal secondary · warm sunlight tertiary · warm off-white background · white cards (Material 3, light + dark)
**Companion docs:** `docs/NEW_UI_ARCHITECTURE_AUDIT.md` (Phase 0 findings) · `docs/NEW_UI_DESIGN_SPEC.md` (Phase 1 binding spec) · worklog §105.

---

## 1. What changed, phase by phase

| Phase | Commit | Changed files | Essence |
|---|---|---|---|
| 0 Audit | fa36bbf | +audit doc | Full-source audit: inventory, half-wired subsystems, duplication map, ~30 UX defects, ranked security findings (deferred to a separate wave), never-break contracts |
| 1 Design | 17d68c7 | +spec doc | Token system, shell spec, 11 screen specs, 7 acceptance journeys, copy rules |
| 2 Shell | 88aa4b0 (+3113a09 import fix) | AppNav + 7 screens + EventBanner.kt + strings ×15 | Top-bar titles for nested routes (BackTitleRow retired — 8 call sites), bell unread badge, presence chip, ONE event banner (EventBannerBus finally collected), transitions centralized (12 copy-pastes → 4 functions), kind-aware `add/progress`, ON_RESUME permission refresh in Settings/Tracking |
| 3 System | a8cbe0b (+e14ef57 API fixes) | Theme.kt + components | Clear Skies palette; badge tones remapped (LIVE/family = teal, guest = warm yellow); dead components deleted (QuickActionTile, PermissionDeniedPanel); new: AppChip (≥48dp), CountdownChip, NewChip, RetryRow, FeatureCard (absorbs AddFeatureCard), SecureQrPlate, InfoSheet |
| 4 Core screens | 094e41e | Home/Family/MemberDetail/Pairing/Settings | Greeting/countdown/from-line via full-sentence resources; status tile label = destination tab name; ONE pairing CTA; **re-pair affordance for dead links** (family + guest); nickname editor full-width with persistent saved note; chooser FeatureCards tone-coded; QR via SecureQrPlate; scan dialog text buttons; Settings device tiles merged |
| 5 Advanced | 9089218 | Notifications/SessionViewer/Tracking | Filters wrap (FlowRow, ≥48dp chips); mark-read label fixed (was "OK"); unread = dot + "New" text chip; unknown event types get a generic localized label; diaglog behind InfoSheet; SelfPreview flexible height; watch-error RetryRow with keyed listener restart; tracking rows migrated to the one list-tile language |

**Net:** 40 files changed, ~1,800 insertions, ~550 deletions, 0 backend files touched.

## 2. Security & data contracts (Phase 6 verification)

- `firestore.rules`, `cloudflare/`, `wrangler.toml`, `AndroidManifest.xml`, both repos' data contracts: **zero diff** (git-verified: `git diff main...HEAD -- firestore.rules cloudflare/ wrangler.toml` is empty).
- No new listeners anywhere: the shell badge reads the in-memory NotificationsLog flow; the presence chip is local lifecycle truth; the banner re-publishes logged events. §75 quota discipline preserved (the one shared HomeViewModel listener set remains the app's only rels/sessions listener).
- Deep-link matrix: every route the notification center can emit is provably resolvable — new `DeepLinkMatrixTest` (5 tests) guards `notifRouteFor ↔ AppRoutes.isResolvable` parity in CI, extending the existing literal-route guards in `NotifCenterTest`.
- SessionNotifier (dead code), invitation-token readability, legacy liveLocations read path, TURN exposure: **documented in the audit §7, deliberately NOT bundled into this branch** — each requires a rules change + the probe battery; bundling them silently into a UI branch would violate the master prompt's phase discipline.

## 3. Tests executed (evidence)

- **CI (Android PR Checks, branch):** compileDebugKotlin + `:app:testDebugUnitTest` + assembleDebug — **success** on e14ef57 and 9089218 (the two commits that fixed the two gate-fix waves; earlier failures were import/API compile errors caught by CI and fixed same-day).
- **Unit tests:** 94 JVM cases across 6 files (89 before + 5 new DeepLinkMatrixTest) — run in CI on every push.
- **Local gates:** repo's `static_gates.py` (§104 contract) ALL PASS; phase batteries (XML 15/15 well-formed, brace balance, R.string existence, import lint, wiring checks) ALL PASS.
- **NOT claimed:** instrumented/Compose-UI tests (none exist in the repo), physical two-device session verification (Owner's manual matrix, as documented in every prior wave), visual screenshot review (needs a device/emulator — listed in limitations).

## 4. Known limitations (honest list)

1. **Tracking map surface:** not built (deferred). NAVIGATION_MAP marked it "later wave" before the redesign; the tab shows the sharing controls + member list as before. osmdroid wiring needs its own careful wave (lifecycle, permissions, marker freshness).
2. **Recipient-side LIVE** still derives from pc-CONNECTED (helper side is frame-gated and untouched). Changing recipient truth is an engine change requiring a device-verified wave — tracked, not smuggled in.
3. **45-key localization lag** in the 13 non-Bengali locales predates the redesign (late v0.87–90 keys); all NEW redesign strings shipped in all 15 locales.
4. `tracking/places` remains the honest WipTab (its notification routing is guarded by tests; the real Places screen needs the place CRUD UI wave).
5. Physical-device matrix (J1–J7 journeys, dark mode, 1.3× font, slow network) — Owner's two-phone checklist; everything compile/test-gated in CI is green.

## 5. Remaining manual steps for the Owner

1. Review + merge PR #4 (no auto-merge per master prompt §17).
2. After merge, `android-build.yml` produces the debug + release APKs (signed release via the existing CI secrets + AXML verify gate).
3. Two-phone manual matrix: J1 get-help · J2 help-family · J3 family pairing · J4 guest pairing · J5 see-location · J6 stop-sharing · J7 notification taps + badge count; plus dark mode, bn + en, large font, airplane mode.
4. Revoke the GitHub PAT shared in chat when done pushing (recommended each time one is shared).

## 6. Follow-up waves recommended (not in this branch)

- Security wave: §7.1/§7.2/§7.4 of the audit (token-in-doc, legacy liveLocations read, REQUESTED→EXPIRED writer) with the full probe battery.
- Map wave: osmdroid on the Tracking root + places CRUD screen (kills the WipTab).
- Recipient-LIVE frame-gating engine wave.
- Localization backfill: the 45-key lag in 13 locales.
