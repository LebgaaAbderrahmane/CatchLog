# Harbor Ledger UI Redesign

| Item | Value |
|---|---|
| Scope | Android UI/UX visual redesign across existing screens (no new product features or schema changes) |
| Branch | `feature/CL-033-harbor-ledger-redesign` on top of PR #61 (`be0a8dc`) |
| Design direction | **Harbor Ledger** — modern maritime field journal meets precise financial tool |
| Verification | 123 JVM tests, 94 instrumented tests, lint, debug APK and androidTest APK all pass |

## 1. Research inputs

- Material 3 Expressive guidance: tonal color roles, emphasized display typography, shape contrast, flexible navigation/action hierarchy.
- Material 3 search/filter-chip/app-bar/button guidance: persistent search, single-select filter chips, one primary action per region, bottom-reachable controls.
- Mobile touch/accessibility principles: 48dp minimum targets, thumb-zone placement, persistent field labels, visible focus, merged TalkBack labels, WCAG AA contrast.
- Marine/fishing logbook references (Kiwi Dynamics, Archipelago FLOAT, Fishserve CEDRIC, Deckhand redesign, Mofi): outdoor readability, simplified primary controls, offline status visibility, clear catch/financial summaries.
- Financial dashboard references: one hero metric first, exact tabular figures, summary-before-detail hierarchy, reduce visual noise.

## 2. Design system

### Palette (`values/colors.xml`)

| Role | Token | Hex |
|---|---|---|
| Deep Harbor Ink | `catchlog_ink` | `#092536` |
| Salt Mist background | `catchlog_background` | `#F4F8F6` |
| Foam surfaces | `catchlog_surface` | `#FFFFFF` |
| Sea Glass containers | `catchlog_teal_container` / `_soft` | `#D6ECE8` / `#E6F4F2` |
| Working Teal | `catchlog_teal` | `#097A78` |
| Signal Amber | `catchlog_amber` / container | `#F2B544` / `#FFF3D6` |
| Alert Coral | `catchlog_error` / container | `#B83A2A` / `#FFF1ED` |
| Slate secondary | `catchlog_text_secondary` | `#526873` |

Key contrast checks: white on Working Teal **5.16:1**, white on Alert Coral **5.71:1**, Slate on Salt **5.47:1**, Ink on Sea Glass **12.80:1** — all AA for normal text.

### Typography

- **Space Grotesk** (bundled variable TTF) for headings, screen titles, hero numbers, card titles.
- **IBM Plex Sans** (bundled variable TTF) for body, labels, action text.
- OFL license texts are included under `docs/licenses/`.
- Fonts add ~660KB to the debug APK and require no network/raster decoding.

### Shape, elevation, iconography

- Flat tonal surfaces with 1dp `#D5E3E0` borders; no glassmorphism or heavy shadows.
- 22dp cards, 28dp dark hero panels, 16dp form fields, fully rounded pill buttons and filter chips.
- Dark navy hero panels use a subtle 3-line tide-contour vector motif (`ic_tide_lines`) sparingly.
- Rounded line/vector icons (`ic_trip`, `ic_vessel`, `ic_sync`, `ic_profile`, `ic_invite`, `ic_mail`, `ic_lock`, `ic_delete`, etc.). Existing brand fish mark is retained on Login and splash.

### Reusable styles (`values/themes.xml`)

- `Widget.CatchLog.Button.Primary` — Working Teal pill, white label, 56dp height.
- `Widget.CatchLog.Button.Tonal` — Sea Glass pill with ink label.
- `Widget.CatchLog.Button.Outlined`, `.Text`, `.Danger`, `.DangerOutlined`, `.Filter`.
- `Widget.CatchLog.TextInputLayout` / `.Dropdown` — outlined fields with 16dp radius, white fill, teal focus stroke, coral error styling and helper text support.
- `Widget.CatchLog.Toolbar` — Salt Mist bar, Space Grotesk title, ink navigation icon and accessible navigation description.
- Reusable backgrounds: `bg_card`, `bg_card_tonal`, `bg_hero_panel`, `bg_hero_card`, `bg_sheet_top`, `bg_status_pill`, `bg_icon_tile(_soft/_amber)`, `bg_avatar`, `bg_notice_amber`, `bg_error_card`.

## 3. Screen updates

- **Login / Welcome:** dark navy hero with circular brand mark, white wordmark, tagline, workspace pill and tide motif; white form card with leading icons, primary teal Sign in pill, helper note and separate tonal/outlined account creation buttons.
- **Owner sign-up / Captain join:** grouped white cards for Account and Business, leading icons, password helper text, privacy note, primary submit pill.
- **Home / landing (Owner & Captain):** navy hero with role chip, workspace title, avatar initials and sync status pill; 2×2 dashboard tiles (Trips, Vessels, Owner-only Invite Captain, Profile) plus Sync controls row; **Recent trips** list populated from `TripRepository`/`VesselRepository` with up to 3 recent trip cards and navigation to trip detail. Captain layout expands Profile full width when Owner-only invite is hidden.
- **Trips list:** persistent search field with icon, pill filter chips (single-select behavior now implemented with checkable MaterialButtons so chip shape/states are correct), date range fields with shorter labels, vessel dropdown, pill sort chips, result count and card list.
- **Trip detail:** dark trip hero with reference/status/sync label, conflict card, read-only notice, navy financial estimate card with large Space Grotesk result and revenue/costs/counts, trip information card, action buttons, export controls and Trip ledger buttons.
- **Entry lists:** card lists with icon tiles, distinct empty titles/explanations, primary Add pill.
- **Editors (trip, vessel, catch, expense, sale, profile, change password):** grouped white form cards, consistent field styling, descriptive section headings, pill save buttons, destructive outlined buttons, loading/progress/error cards.
- **Delete account:** coral warning card, amber offline/pending notices, white confirmation card with typed email field and full-width coral Delete pill.
- **Vessels list/detail:** card rows with vessel icon tile/registration; centered vessel detail card with boat icon tile, name, registration chip, notes and Owner action buttons.
- **Profile:** profile header card with initials avatar, role chip and business line; grouped Account, Session and Danger zone cards.
- **Invite Captain:** business summary card, primary Generate pill, sea-glass invite result card with large letter-spaced code and copy/share actions.
- **Sync controls:** dark hero status card, primary Sync now button, waiting/last-success card and conflict attention card.
- **Session gate:** updated splash wordmark to Space Grotesk/brand palette.

List item TalkBack descriptions from CL-030 are preserved; item child text remains excluded from duplicate announcements, and all controls keep 48dp minimum touch targets.

## 4. Code changes

- Added bundled fonts and OFL license files.
- Updated `colors.xml`, `dimens.xml`, `themes.xml` plus new color selectors and vector/shape drawables.
- Reworked XML layouts for all user-facing screens while preserving existing view IDs, binding contracts, validation, sync/conflict behavior and navigation routes.
- `MainPlaceholderFragment` now observes trips/vessels and renders the Recent trips RecyclerView; avatar shows role initials and Captain tile layout expands Profile.
- `ProfileFragment` derives initials for the avatar.
- `TripDetailFragment` renders the estimated result as a standalone hero figure (label moved to a separate static caption).
- `TripListFragment` manages checkable filter/sort chips directly while preserving ViewModel state and SavedStateHandle restoration.
- Instrumented tests updated only where the redesigned taller layouts required explicit `scrollTo()` before tapping/asserting below-the-fold controls, or where scroll viewport behavior changed; `MainActivityTest` launches after test-container setup for deterministic isolation. No UI behavior assertions were weakened.

## 5. Verification

- JVM: **123 tests, 0 failures**.
- Connected API 37 emulator: **94 tests, 0 failures, 0 skipped**.
- `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` passed.
- Manual emulator visual checks (1440×3120): Login, Owner Home, Trips list + filter chips, Trip detail finance hero, Profile and Sync controls screenshots inspected for spacing, alignment, contrast and overflow; Sign-up currency hint shortened after initial check.
- Existing hosted Supabase dev project and seeded fixtures remain compatible; no backend changes.

## 6. Boundaries / follow-ups

- This pass uses the existing stack navigation and dashboard quick-action tiles instead of introducing a new bottom-navigation architecture; that preserves the existing back-stack guarantees and session routing.
- Dark theme, custom brand animations and image assets are intentionally not included in this pass; the light Harbor Ledger theme is the agreed baseline direction.
- Entry list remains one screen per entry type (Catches/Expenses/Sales) rather than a merged tabbed ledger; all three share the new card system.


## 7. Follow-up refinements

See `docs/45_HARBOR_LEDGER_NAV_HOME_FILTERS.md`: the Home dashboard tiles were replaced with bottom navigation + stats/attention/featured/recent-trip cards, Home hero wave lines were removed, Invite Captain moved to Profile, and Trips filters moved into a bottom sheet with date pickers.
