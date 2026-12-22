# Fish Species Dropdown for Catches and Sales (PR #64 Follow-up)

| Item | Value |
|---|---|
| Scope | PR #64 fixes on `feat/fish-species-dropdown` (no backend/schema changes) |
| Behavior | Catalog species dropdown for catches; catch-filtered species dropdown for sales; cached icons; clear empty-state helpers |
| Verification | 131 JVM tests, connected API 37 suite, lint and debug APK build (see §5) |

## 1. Catch species dropdown

- Replaced the free-text catch species field with a locked Material exposed
  dropdown (`MaterialAutoCompleteTextView`) showing the 28 Mediterranean
  species in `FishSpeciesCatalog` with their bundled WebP icons.
- The stored value remains the species name (required, 1–80 characters);
  repository/validation/RLS contracts are unchanged.
- Selecting a species shows its icon as the field start icon, scaled and
  cached (see §4).

## 2. Sale species dropdown

- New and edited sales show a locked species dropdown listing only species
  already logged as catches on the current trip.
- Catch species are matched by English or French catalog name, trimmed,
  case-insensitive, deduplicated, and returned in catalog order. For example,
  catches `maquereau`, `Sardine`, and `Thon` offer `Mackerel`, `Sardine`,
  `Tuna`.
- **No catches:** the sale species field is disabled and shows
  “Log a catch first to select a species”.
- **Catches exist but none match the catalog:** the field is disabled and
  shows “No caught species are available in the sale list”.
- **Legacy/existing sales:** an existing sale whose stored species is outside
  the catalog is still displayed as stored. ViewModel validation is unchanged,
  so other fields can still be saved without silently rewriting its species;
  standardize the catch/sale species to a catalog entry to change it through
  the dropdown.
- State restoration (`SavedStateHandle`) and rotation rebuild the available
  sale-species list from the trip’s catches and preserve the current draft.

## 3. Architecture and resource boundary

- `domain/model/FishSpeciesCatalog.kt` is now pure Kotlin: `FishSpecies(name,
  frenchName)` has no Android `R`/`DrawableRes` dependency.
- `ui/entries/FishSpeciesIcons.kt` maps canonical species names to bundled
  `R.drawable.*` WebP resources. The dropdown adapter uses this mapping and
  hides the icon slot if a non-catalog species is ever rendered.
- Helper strings are resources:
  `entry_sale_species_requires_catch` and
  `entry_sale_species_no_matching_catch`.
- No Room entities, migrations, repositories, Edge Functions, or RLS policies
  changed.

## 4. Performance polish

- The 28 species WebPs were originally 512 px files in densityless
  `res/drawable/`, which Android scales up for high-density screens (about
  3.5× on the 560 dpi emulator) and which triggered lint `IconLocation`
  warnings. They now live in `res/drawable-nodpi/` resized to a maximum edge
  of 192 px, keeping them crisp for 44 dp/21 dp uses while cutting decode
  memory substantially.
- Selected-species start icons are decoded/scaled only when the species name
  changes, cached per drawable resource, and cleared when the fragment view is
  destroyed. Previously every render emission (including each keystroke in
  weight/amount/notes) re-decoded and re-scaled the WebP.
- Dropdown adapters/rendering caches are reset when the view is recreated so
  back-stack view recreation still binds the correct sale species list.
- Expense category adapter is bound once per screen instead of being recreated
  on every render.

## 5. Tests and verification

- JVM (`:app:testDebugUnitTest`): **131 tests, 0 failures**. Added
  `FishSpeciesCatalogTest` (catalog uniqueness, English/French/trim/case
  lookup, canonicalized filtering, empty/unmatched cases),
  `FishSpeciesIconsTest` (all 28 species mapped to distinct resources), and
  ViewModel sale tests for catch-derived species, no-catch/unmatched states,
  new-sale draft restoration, existing-sale load, and existing-sale draft
  restoration.
- Instrumented (`:app:connectedDebugAndroidTest`, API 37 emulator):
  **98 tests, 0 failures, 0 skipped** (Gboard disabled on the API 37 AVD
  because its text-input dialog focus quirk otherwise leaves the filter sheet
  unfocused after cancelling a DatePickerDialog). Updated `CatchWorkflowTest`
  and `SaleWorkflowTest` to drive species through the locked dropdown;
  coverage includes start icon presence, sale dropdown exclusion of uncaught
  species, rotation/edit restoration, no-catch helper, unmatched-catch helper,
  and read-only disabled fields.
- `:app:lintDebug` (0 errors; the 28 new `IconLocation` warnings are resolved
  by using `drawable-nodpi`), `:app:assembleDebug`, and
  `:app:assembleDebugAndroidTest` pass.
- Debug APK build `129c7be55f15368674fd7f6617e98b3c2065fe59a84bb10b1c7b38250df8d592`
  (17 MiB) installed and launched on the physical Redmi `21121119SC`
  (Android 11 / API 30) for manual testing.

## 6. Asset provenance

The 28 WebP icons were added by PR #64 without source or license metadata.
See [`docs/licenses/FishSpeciesIcons-NOTICE.md`](licenses/FishSpeciesIcons-NOTICE.md):
they are documented as unverified/development-only until the contributor or
owner records an origin and redistribution license (or replaces them).
