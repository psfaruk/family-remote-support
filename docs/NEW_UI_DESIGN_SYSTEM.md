# NEW UI DESIGN SYSTEM — Family Remote Support v2

> Status: **AS-BUILT v2.0.0 (Owner-approved D1–D7, worklog §117; phases 1–13 implemented on feature/v2-implementation — W1 pairing window and the 30-day W2 clock are the only dated items outstanding; deploy/probe/two-device checklist are the Owner's runbook).** The Owner directed a fresh visual concept ("do not blindly reuse the previous Clear Skies appearance"). Three directions are specified; one is recommended with a density-tier mechanism. Tokens replace (not extend) the Clear Skies token set; component APIs and a11y contracts carry over — the redesign is a reskin + density layer on a proven component library (`Buttons/Cards/States/Badges/Chips`), not a rewrite.

## 1. Concept A — "Premium Family Hub"

| Dimension | Specification |
|---|---|
| Palette | Indigo-slate primary `#2F4A6E`, porcelain background `#F7F8FA`, sage secondary `#5E8B7E`, brass accent `#B98A2F`, alert `#B4443C`; dark: ink-blue surfaces `#1B2230` |
| Typography | Inter-style sans; title 24/26, body 16/24, label 13 — standard density |
| Buttons | Filled pill (primary), tonal pill (secondary), 56 dp targets |
| Cards | Elevated 12 dp-radius cards with 1px hairline + soft shadow; status strip on the leading edge |
| Navigation | 4 tabs + prominent FAB-style "Ask for help" affordance in Home |
| Icons | Rounded duotone set, 24 dp, badge overlays for freshness |
| Hierarchy | Dashboard-forward: status hero → KPI-style family status grid → activity |
| Dark mode | Full mirror, OLED-friendly backgrounds |
| Accessibility | Standard contrast (AA), 48 dp targets |
| Strengths / weaknesses | Feels premium & information-rich / density skews adult-supporter; elders get smaller text and more simultaneous choices |

## 2. Concept B — "Morning Light" (Senior-First) — RECOMMENDED BASE

| Dimension | Specification |
|---|---|
| Palette | Warm paper `#FAF6EF`, ink text `#23211C`, primary teal `#0E6E5C` (calm, non-clinical), accent amber `#C97B12` (attention/countdowns), alert `#B3424E`, success `#2E7D4F`, guest = neutral clay `#7A6A58`; dark: warm charcoal `#1E1B17`, paper→`#2A2620`, same hues lifted |
| Typography | One humanist sans family; **senior scale: display 28/34, title 22/28, body 18/26, label 15/20**; standard scale for supporter-density screens (24/22/16/13) |
| Buttons | Full-width rectangular (12 dp radius), 64 dp target height, **one filled primary per screen**, text + icon, never icon-only |
| Cards | Flat warm surfaces, 16 dp radius, 0 elevation, 2 dp tonal outline — elevation is expressed by outline, not shadow |
| Navigation | 4 tabs, 64 dp targets, word labels always visible (no icon-only) |
| Icons | Simple line set 26 dp with text labels beside; status = shape + color + word (never color alone) |
| Screen hierarchy | Progressive disclosure: one purpose, one primary action; advanced controls behind "More" |
| Dark mode | Full warm mirror; night-shift-safe (no blue-rich backgrounds) |
| Accessibility | AAA-contrast text pairs (≥7:1), TalkBack semantics contract, 64 dp targets in senior tier |
| Strengths / weaknesses | Serves the mission (elderly + first-time users, Bangla-first); warm palette distinguishes from the previous blue identity / risks feeling "simplified" to younger supporters — mitigated by the density tier below |

## 3. Concept C — "Modern Support Center"

| Dimension | Specification |
|---|---|
| Palette | Graphite `#1F242B`, electric blue `#2563EB`, signal green `#16A34A`, amber `#D97706`; light `#F4F5F7` |
| Typography | System sans, 14–20 range, tabular numbers for deadlines |
| Buttons | Compact filled rectangles 48 dp, keyboard-accessible, cmd-style shortcuts |
| Cards | Dense list rows, dividers, sticky headers; console feel |
| Navigation | 4 tabs + top "console" bar (presence, connection health, session clock) |
| Icons | Sharp outline 20 dp; status = colored led + label |
| Hierarchy | Console: activity-first, session timeline, health panel |
| Dark mode | Default-dark console |
| Accessibility | AA |
| Strengths / weaknesses | Efficient for power supporters & diagnostics / worst for the elder persona; feels like an IT tool at the bedside of a parent |

## 4. Recommendation: Concept B base + a two-tier density system ("B+")

**Recommended: B (Morning Light) as the single visual identity, with an automatic Density Tier** —
- **Senior tier (default):** elder-facing screens (Home, Session Flow, My Sharing, Places, Notifications, member-detail actions) use the 18 sp body / 64 dp target / one-primary-action rules.
- **Standard tier:** supporter-dense screens (map details, history charts, session feed columns) use the 16 sp / 48 dp variant of the SAME palette and components.
- Tier is chosen by the onboarding role emphasis + a Settings toggle ("Larger, simpler layout"), per-screen role designation decides defaults; both tiers share tokens so nothing forks visually.

Why B over A and C: the product's binding constraint is the supported person (audit F1 audience; Bangla default; RTL locales; 15 locales with long German strings). B is the only concept whose failure mode is benign (a younger supporter sees bigger controls) rather than exclusionary (an elder sees small text). A is retained as the "polish" reference for finish quality; C is retained as the diagnostic-mode reference (its console patterns are proposed for the engine `diag` sheet only).

**Devil's advocate on B:** (a) warm palette may feel less "trustworthy-tech" — countered: teal primary keeps it calm-professional, and warmth fits a family product in South Asian visual culture; (b) two tiers could drift into two designs — countered: tiers differ ONLY in type/target-size scale and per-screen primary-action count, enforced by token set + lint-style component review at PR time; (c) 64 dp targets cost vertical space on small phones — countered: that is exactly what progressive disclosure buys (less on screen).

## 5. Token tables (Concept B)

**Color (light / dark):**
| Token | Light | Dark |
|---|---|---|
| `surface/paper` | `#FAF6EF` | `#2A2620` |
| `surface/raised` | `#FFFFFF` | `#33302A` |
| `on/primary-text` | `#23211C` | `#EDE7DC` |
| `primary` | `#0E6E5C` | `#34D6BC` (text-safe lift) |
| `on/primary` | `#FFFFFF` | `#0B241F` |
| `accent/attention` | `#C97B12` | `#E0A94E` |
| `alert` | `#B3424E` | `#E58A93` |
| `success` | `#2E7D4F` | `#5FBB84` |
| `guest/clay` | `#7A6A58` | `#B7A48D` |
| `outline` | `#E5DFD3` | `#4A443A` |

**Type (senior tier):** display 28/34 · title 22/28 · body 18/26 · label 15/20 · assist 15. **Type (standard tier):** title 22/28 → 20/26 · body 16/24 · label 13/18.
**Spacing/shape/motion:** 8 dp grid; radius 16 (cards) / 12 (buttons) / 8 (chips); motion = the audited budget only (tabs 150 ms, nested 200 ms — NAVIGATION_MAP §4); NO new animation classes (no shimmer beyond existing skeletons).
**Components:** existing library reskinned — BigButton (64 dp senior), TextActionButton, WideOutlinedButton, SectionCard (outline style), FeatureCard, AppListTile, DetailRow, StatusBadge (shape+color+word), CountdownChip (amber), PresenceBadge, KindChip (clay), SecureQrPlate (unchanged black-on-white exception), InfoSheet, EmptyState/ErrorPanel/LoadingSkeleton (warm tones).

## 6. Anti-pattern list (explicitly banned in v2 UI)
More than one primary button per screen; icon-only buttons; text truncation (wrap + expand instead); color-only status; decorative cards with no data; duplicate actions in two places; dashboards for dashboards' sake; any screen with >2 simultaneous calls-to-action in the senior tier; long technical sentences (8th-grade plain Bangla/English, terms explained on first use).

## 7. Localization & RTL contracts
Bangla default; 15 locales full-key parity per commit; longest-locale (de) layout QA; `values-night` variants for both tiers; ar/ur RTL mirrored including badges, chips, nav order, gesture overlay coordinates are RTL-neutral (normalized to video space, already correct); locale-digit formatting via `Fmt` (as-is).

## 8. Evidence to collect at implementation time
Two-device screenshots per journey (BN default + EN), TalkBack pass on new onboarding + density toggle, contrast measurements for the 10 top token pairs, and the 15-locale string-parity script output attached to the PR.
