# NEW UI DESIGN SPEC — Family Remote Support

**Phase 1 deliverable of the complete UI/UX redesign.** Binding source of truth for Phases 2–5.
Companion audit: `docs/NEW_UI_ARCHITECTURE_AUDIT.md` (§10 phase map, §8 never-break contracts).
Audience: the implementation agent + future maintainers. Language of implementation copy: Bengali-first via `values-bn/strings.xml`, English canonical in `values/strings.xml`, all other locales kept in parity.

---

## 1. Design language

**Name: "Clear Skies"** — a premium, friendly, family-first identity.

Principles (ranked):
1. **Five-second comprehension** — the main screen answers "is anything waiting for me? who is my family? how do I get help?" without reading.
2. **One visual language** — every surface is built ONLY from the tokens in §2 and the component APIs in §4. No screen draws raw `Card`/`Button`/hex colors (TrackingTab's raw cards are migrated away). QR plates are the single sanctioned exception (high-contrast black-on-white by scannability requirement) via `SecureQrPlate` which internally documents the exception.
3. **Truth before polish** — badges show state only when the state is real (frame-gated LIVE, server-clock countdowns, no fake progress). Color never carries meaning alone: glyph + text label always (existing Badges rule, kept).
4. **Senior comfort** — the one-step-larger "senior" type scale is retained; ≥48dp touch targets everywhere, primary actions ≥52dp; text wraps, fixed heights are forbidden; layouts verified at 1.3× font scale and 360dp width.
5. **Restraint** — max 2 accent colors visible per screen; motion limited to 150–220ms standard Material easing (existing transition budget kept); no confetti, no looping animation.

Feeling targets: warm off-white daylight pages, white content cards, deep-sky action color, teal for presence/location, warm-yellow only for attention (countdowns, warnings, unread).

---

## 2. Design tokens (Material 3 color roles)

New palette replacing the §92 emerald (direction fixed by the redesign master prompt: sky/deep blue primary, soft teal secondary, warm sunlight-yellow accent, warm off-white background, clean white cards). All values are the only sanctioned hex literals in the codebase — screens read `MaterialTheme.colorScheme.*` exclusively.

### 2.1 Light scheme

| Role | Value | Used for |
|---|---|---|
| primary | `#0E5FA4` deep sky | primary buttons, active tab indicator, links |
| onPrimary | `#FFFFFF` | |
| primaryContainer | `#D6E7FF` | primary-chip bg, selected surfaces |
| onPrimaryContainer | `#0A2E52` | |
| secondary | `#006A60` soft teal | presence/location family surfaces |
| onSecondary | `#FFFFFF` | |
| secondaryContainer | `#C9F0EA` | LIVE badge bg, map accents |
| onSecondaryContainer | `#00332E` | |
| tertiary | `#8A6100` warm sunlight (accessible) | countdown/attention text+icons |
| onTertiary | `#FFFFFF` | |
| tertiaryContainer | `#FFEFC2` | attention chips, unread |
| onTertiaryContainer | `#2A1A00` | |
| error | `#C83C45` (kept) | danger, deny |
| errorContainer | `#F9DEDE` (kept) | |
| background | `#FBF9F5` warm off-white | page |
| onBackground | `#1A1C1B` | |
| surface | `#FFFFFF` clean white | cards |
| onSurface | `#1A1C1B` | |
| surfaceVariant | `#E4E7EA` | hairlines, chips bg |
| onSurfaceVariant | `#5A6470` | secondary text |
| surfaceContainerLowest..Highest | `#FFFFFF` / `#F4F2EE` / `#EEEDE8` / `#E8E6E1` / `#E1DFDA` | tonal elevation ladder |
| outline | `#6F7A85` | borders |
| outlineVariant | `#DCE0E4` | dividers |
| inverseSurface / inverseOnSurface / inversePrimary | `#2A2F2D` / `#F0F2EF` / `#9ECAFF` | snackbars |
| scrim | `#000000` | |
| warning (CompositionLocal, kept) | `#B26A00` | permission/attention panels |

### 2.2 Dark scheme

| Role | Value |
|---|---|
| primary / onPrimary | `#9ECAFF` / `#0A2E52` |
| primaryContainer / onPrimaryContainer | `#0F4A85` / `#D6E7FF` |
| secondary / onSecondary | `#5BD4C6` / `#00332E` |
| secondaryContainer / onSecondaryContainer | `#004A43` / `#C9F0EA` |
| tertiary / onTertiary | `#F0C64B` / `#2A1A00` |
| tertiaryContainer / onTertiaryContainer | `#6B4F00` / `#FFEFC2` |
| error / errorContainer | `#FF8A93` (kept) / `#6E1A1F` (kept) |
| background / onBackground | `#111417` / `#EDEFF1` |
| surface / onSurface | `#191D21` / `#EDEFF1` |
| surfaceVariant / onSurfaceVariant | `#2A2F34` / `#A8B2BC` |
| container ladder | `#0F1215` / `#15181C` / `#191D21` / `#232830` / `#2A2F34` |
| outline / outlineVariant | `#7A8590` / `#2A2F34` |
| inverseSurface / inverseOnSurface / inversePrimary | `#EDEFF1` / `#191D21` / `#0E5FA4` |
| warning CompositionLocal | `#E8A83E` (kept) |

### 2.3 Non-color tokens

- **Type** — SeniorTypography retained verbatim (titleLarge 22/28 … labelSmall 12/16). Display hero (greeting, pairing headline) = titleLarge + `FontWeight.ExtraBold` at 24/30 via `H1Token` wrapper — no new raw styles.
- **Spacing scale** — `4, 8, 12, 16, 20, 24, 32` dp only. Screen gutter `16dp` (was 16–20 mixed), section gap `20dp`, intra-card `12dp`, list-row vertical `8dp`. Exposed as `Spacing` object in the design-system file.
- **Shape ladder** — kept: 8 (badge) / 10 (control) / 16 (card) / 20 (feature) / 22 (dialog).
- **Elevation** — cards: tonal only (`surfaceContainer`), elevation 0; bottom bar: 2dp; dialogs/sheets: 24dp (M3 default). No shadowed cards (kills the M2 look).
- **Icons** — Material core set only (dependency reality). Canonical mapping: Home `Icons.Filled.Home` · Family `Icons.Filled.Person` · Tracking `Icons.Filled.Place` (map-pin reads clearer than LocationOn for elders) · Settings `Icons.Filled.Settings` · bell `Icons.Filled.Notifications` · presence `Icons.Filled.Circle` (8dp dot filled) · unread `Icons.Filled.MarkunreadMailbox` unused — instead numeric badge (§4 Badges). Decorative icons: `contentDescription = null` (rule kept).
- **Motion** — tab crossfade 150ms; nested slide 200ms; badge count change = no animation (truth over sparkle); progress = linear indeterminate only when work is genuinely in-flight (loading skeletons exist).

---

## 3. Navigation hierarchy (the shell)

### 3.1 Top bar (single global, in Scaffold)

- Left: app logo mark (24dp vector: two rings + pin, `ic_launcher_foreground` reused) + `app_title` string.
- Right cluster, in order: **presence chip** (dot + word: ONLINE / OFFLINE from the HomeViewModel presence truth of OWN device — local, no new listener: `PresenceRepo` heartbeat state already in UiState) · **bell with unread count badge** (numeric ≥1, `notifUnreadCount()`; opens `notifications`).
- Title slot: tab roots show nothing extra (app title only) — the tab root's own in-content heading remains (Home greeting, Family title). **Nested screens put their title INTO the top bar** with a back arrow replacing the logo; the in-content `BackTitleRow` is retired (all ~12 call sites).
- Immersive routes (`home/session-flow/{id}`) keep bars hidden (contract §8.4).
- The bell badge must settle within one recomposition of `NotificationsLog` change (it is an in-memory StateFlow — no listener cost).

### 3.2 Bottom bar

Four items, kept semantics: HOME / FAMILY / TRACKING / SETTINGS. Selected = primary color + active indicator (M3 default pill). `saveState/restoreState` contract kept. Touch targets ≥48dp (NavigationBar default 80×64dp — compliant).

### 3.3 Route table (v0.58 target)

Unchanged route strings (deep-link contract §8.1) except:
- `add` root is retired from user paths (only reachable via Family → Add button as today's chooser); route registration kept for deep-link safety.
- `add/progress` gains the `kind` argument passed through (fixes audit §3.7) — additive, no string change.
- `tracking/places` becomes a REAL minimal Places screen (Phase 5): list of place alerts + add button (engine + rules already exist) — kills the WipTab dead-end reachable from live notifications.
- `tracking/{relId}/history` stays WipTab (no notification routes to it today; honest placeholder retained).

### 3.4 Back behavior

Nested → pop to tab root → default back (activity). `notifications` → pop to previous tab root (registered as nested-style push with its own back arrow in the top bar). Deep links → resolve then behave exactly like in-app navigation (never a dead end — kept).

---

## 4. Component hierarchy (Phase 3 builds/tests this)

Existing library is kept and EXTENDED — no rewrite of working components:

| Tier | Components (final API) |
|---|---|
| Buttons | `BigButton` (primary, ≥56dp, loading + optional icon slot) · `WideOutlinedButton` (secondary ≥52dp, `danger=true` variant retained) · `TextActionButton` (tertiary) · `AppChip` (NEW: ≥48dp-height selectable chip, wrapped label, replaces raw FilterChip rows) |
| Cards | `SectionCard` (16dp, tonal) · `FeatureCard` (20dp, icon + title + body + CTA — absorbs `AddFeatureCard`) · `AppListTile` (row inside SectionCard, 48dp min height, chevron/trailing badge) · `SettingsTile` (kept) · `StatTile` (NEW: status grid unit, label + value + tone) |
| Badges | `StatusBadge` (glyph+label, tones: info/ok/warn/error — kept) · `PresenceBadge` (ONLINE/SEEN/OFFLINE — kept) · `KindChip` (FAMILY teal / GUEST tertiary + countdown — recolored) · `UnreadBadge` (NEW: numeric bubble on bell + row-level "new" text prefix for a11y) · `CountdownChip` (NEW extracted: mm:ss + urgency tones + `a11yLabel` param) |
| States | `EmptyState`, `LoadingSkeleton` (kept) · `ErrorPanel` gains retry callback (replaces dead-end raw errors) · `RetryRow` (NEW: error + retry in one line for inline surfaces) · `Banner` (NEW: collects `EventBannerBus` in RootShell — info/warn/error, dismiss) |
| Dialogs/sheets | M3 `AlertDialog` with **plain text buttons only** (no BigButton-in-dialog — fixes ScanScreen overflow) · `InfoSheet` (NEW: bottom-sheet for "technical details" (diag tail, coordinates, engine truth) — content collapsible, off the main path) |
| QR | `SecureQrPlate` (NEW: theme-aware frame + the sanctioned white plate exception, sized by `fillMaxWidth().aspectRatio(1f)` — no fixed dp) |

Dead components (`QuickActionTile`, `PermissionDeniedPanel`) are deleted, not redesigned.

---

## 5. Screen-by-screen layout specification

Layout grammar everywhere: `LazyColumn` (or Column+verticalScroll for short pages), gutter 16, section gap 20, card padding 16. Every screen = optional Banner + content. Bottom padding accounts for the bottom bar inset.

### 5.1 HOME (`home`)

1. **Greeting block**: time-aware greeting line (localized glue via full-sentence string resource `home_greeting_name` with `%1$s` — kills hardcoded `", "`), name in onPrimaryContainer chip, sub-line = one sentence of status truth ("সব ঠিক আছে" when nothing pending / "একটি সাহায্যের অনুরোধ অপেক্ষা করছে" when pending).
2. **Consent hero** (only when REQUESTED incoming): full-width FeatureCard — requester name prominent, device model line, CountdownChip, one sentence why-asked, `BigButton` ALLOW (primary), `WideOutlinedButton` DENY (danger). Error state inside the card as RetryRow. This card is ALWAYS first content item — never behind a list (kept contract).
3. **Now row** (only when active/sharing): one StatTile pair — screen share state + session countdown with stop control inline (existing live cards merged, visually one unit).
4. **Quick actions**: 2×2 AppChip grid — Get help · Help family · Add a phone · View tracking — labels match destination tab names (fixes 5.4 mismatch: label = `nav_family` etc.).
5. **Family glance**: horizontal AppListTile row of member chips (avatar initial, presence dot) → FAMILY tab. Only when rels exist.
6. **Recent activity**: last 3 events (sessions + notifications merged, existing feed) with relTime. Empty → EmptyState with one CTA.
7. ONE error surface rule: `ui.error` renders as Banner at top OR RetryRow inside the failing card, never both (fixes 5.5).

### 5.2 FAMILY (`family`)

1. Title block: `nav_family` + one-line explainer.
2. **Member list** (SectionCard + AppListTile per member): leading = 40dp avatar circle (initial on primaryContainer), title = nickname, second line = model · last-seen relTime, trailing = PresenceBadge + KindChip (guest: countdown-colored). Sort: family first then guest (kept), then by last-seen desc.
3. Past/revoked rels: collapsed "আগের সংযোগ" expander (one row) → same list but each row's CTA = **re-pair** arrow (fixes 5.7: no dead detail navigation).
4. Footer: `BigButton` Add a new phone (primary) — single CTA (empty state's second CTA removed, fixes 5.12).

### 5.3 MEMBER DETAIL (`family/{relId}`)

Top bar: back + member name.
1. **Connection card**: avatar 56dp, nickname (editable via inline pencil → dialog with proper save feedback), presence + KindChip, model, "helper/recipient role" line in plain words, member since, guest expiry CountdownChip when applicable.
2. **Actions card**: Help this member (BigButton, primary — family only) · Ask for help (WideOutlined) · Remove/revoke (WideOutlined danger + AlertDialog confirm — kept) · re-pair CTA when past.
3. **Security card** (plain-Bengali): one sentence per fact — what this relationship allows today, what it never allows without fresh consent. No Firestore words (§102 rule kept).
Nickname save: dialog-level Save with snackbar confirmation (fixes 5.8).

### 5.4 PAIRING JOURNEY (`add/*`)

Guided steps, one thing per screen (chooser already exists — polished):
- **Chooser** (`add`): explainer (2 sentences) · FeatureCard FAMILY (teal) · FeatureCard GUEST (tertiary, "২ ঘণ্টা, নিজেই খারিজ হবে") · scan CTA · legend. FeatureCard absorbs AddFeatureCard (fixes duplication).
- **Create** (`add/family|guest`): step chip "১/৩", explanation of what happens, nickname field, BigButton create → PENDING.
- **PENDING**: SecureQrPlate (width-fill, aspect 1:1), CountdownChip ("মেয়াদ শেষ: mm:ss"), mono code + copy/share buttons (plain text buttons), cancel TextActionButton. Success → auto-advance to permissions step (kept).
- **PROGRESS** (`add/progress`): kind passed through (fixes audit §3.7); states: waiting (skeleton + honest copy) / paired (success card + next) / cancelled / expired (RetryRow: create new).
- **SCAN** (`add/scan`): role hint, scan BigButton, manual code entry card (6-field mono boxes optional → simple one-field), role-preview AlertDialog redesigned to text buttons (fixes 5.11).

### 5.5 TRACKING (`tracking`)

1. Title + one-line privacy-first explainer.
2. **Own sharing card**: status StatusBadge (OFF/ON/ONCE/…), scope in words, stop BigButton (danger) when on; consent sheet before enabling (existing shared LocationSharingControls — restyled to library buttons).
3. **Map card** (NEW, Phase 5): osmdroid map, own position marker + authorized member markers, freshness ring; 200dp min height, `weight(1f)` flexible — not fixed. Fallback text row when no authorization exists.
4. **Members list**: AppListTile rows (migrate off raw Card, fixes 5.13 part) — presence + last-updated + freshness word; → detail.
5. On ON_RESUME refresh perms (fixes 5.15 staleness — same for Settings).

### 5.6 TRACKING DETAIL (`tracking/{relId}`)

Top bar back + member name. Connection card (kept) · position card: freshness word + updated relTime + accuracy + coordinates in InfoSheet ("প্রযুক্তিগত তথ্য" expander — main card shows locality words only) · open-in-maps BigButton (kept) · RetryRow on watch error (fixes 5.14) · read-only recipient note.

### 5.7 PLACES (`tracking/places`, NEW minimal)

List of places (name, radius, arrive/depart badges) + Add place dialog (name + radius + arrive/depart toggles — engine/rules already exist; this kills the notification dead-end). Edit/delete via row menu.

### 5.8 SETTINGS (`settings`)

Five groups as master prompt §10 — Account (profile card + nickname edit) · Device (THIS device card: model, deviceId short, assist status StatusBadge; family/guest tiles merge into ONE "পরিচিতি তালিকা" tile → FAMILY, fixes 5.26) · Privacy & Security (location/sharing/guest/permissions checklist rows → dialogs; ON_RESUME refresh, fixes 5.27) · Preferences (theme radio rows unified via AppChip group, language, notifications toggle, data-saver note) · About (version, support, privacy, red sign-out + confirm — kept). Every tile: icon + title + one-line description + chevron.

### 5.9 NOTIFICATIONS (`notifications`)

Top-bar back + title. Filter chips → AppChip row, WRAPPED (FlowRow) not horizontal-scroll, ≥48dp (fixes 5.24). Event rows: unread = leading dot + "নতুন" text chip (fixes 5.23 a11y), 2-line label, relTime, category chip; mark-read button labeled `notif_mark` (NEW string, fixes 5.22); Mark-all + Clear retained. Unknown types → generic label `notif_ev_unknown` (fixes 5.25).

### 5.10 SESSION VIEWER (`home/sessions/{id}` ACTIVE branches)

Helper: **state ladder header** (StatusBadge: CONNECTING → WAITING_PEER → CONNECTED-no-video → LIVE(frame-gated only) → RECONNECTING → FAILED → ENDED — mapped from engine state+frameStats; recipient side LIVE additionally requires first frame evidence where available, else "সংযুক্ত" without LIVE claim) · video surface (weight-based, aspect from frameSize when known — removes 9:16 guess) · control dock: nav-injection as 3 AppChips row (label below icon, fixes 5.20) + TypeBox (500-char budget shown as counter) · data-saver toggle · InfoSheet "প্রযুক্তিগত তথ্য" holds diag tail + stats (fixes 5.17) · **End session BigButton pinned bottom** (always visible, single — stop-sharing secondary moved above with spacing, fixes 5.18).
Recipient: warn card · projection launcher BigButton · self-preview `weight(1f)` flexible height (removes 160dp fixed) · AssistOffBanner (kept) · Stop sharing (danger) · End session pinned.

### 5.11 SESSION FLOW (`home/session-flow/{id}`)

Kept 5-window machine + auto-skip (§8.4 contract). Visual refresh only: step chip, one window per screen, ✕ gets `sf_exit` contentDescription (fixes 5.21), LIVE window blocks regrouped: status → preview → controls, danger actions separated by a divider + 24dp gap.

---

## 6. User journeys (acceptence threads for Phase 7)

- **J1 Get help** (Owner/elder): Home → "সাহায্য চাই" AppChip → member chooser → confirm → REQUESTED (hero card shows countdown on BOTH phones) → helper allows → immersive flow on recipient phone (one permission per window) → LIVE → End.
- **J2 Help family**: notification tap (or Home hero) → session detail → viewer (state ladder) → controls → End.
- **J3 Add family phone**: Family → Add → chooser → family → create → show QR 5min → other phone scans → progress PAIRED → permissions step → done appears both sides.
- **J4 Guest helper**: chooser → guest card (2h explainer) → same → KindChip shows countdown on both.
- **J5 See family location**: Tracking → map card / member row → detail (freshness, accuracy, coordinates sheet).
- **J6 Stop sharing**: Tracking → own card → Stop (danger, confirm) → OFF badge + authorization revoked.
- **J7 Notifications: notification tap → correct screen (deep-link matrix: every type in NotifCenter map); bell badge count decrements on mark-read.

---

## 7. Copy & tone rules (Bengali-first)

- Plain words only; the §102 no-backend-words rule is absolute (no "Firebase/Firestore/সার্ভার কোনও নাম" in user copy).
- Full-sentence resources for composites (greeting+name, "X এর ফোন", countdown labels) — zero Kotlin string concatenation of user-visible fragments (audit's literal list all fixed at Phase 3/4).
- Countdown/technical numbers keep locale-digit formatting via Fmt (kept).
- Every destructive/irreversible action copy states the consequence in the confirm dialog.
- Buttons are verbs; titles are nouns; status badges are ≤2 words.
