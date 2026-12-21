# Harbor Ledger Follow-up 2 — Date Pickers, Performance, Home Money, Currency Dropdown, and Trip Detail Tabs

| Item | Value |
|---|---|
| Scope | Follow-up polish on Harbor Ledger redesign (PR #62 branch) |
| Changes | Global date/date-time pickers, performance optimizations, Owner money card, currency dropdown, Trip detail top card + 4 tabs + app-bar actions + fixed bottom actions + pull-to-refresh |
| Verification | 124 JVM tests, 96 instrumented tests on API 37 emulator, lint and APK builds pass |

## 1. Every date field uses a picker

- Added shared `ui/common/DateTimePicker.kt`:
  - `showUtcDatePicker(...)` opens a native date picker and stores `YYYY-MM-DD` in UTC.
  - `showUtcDateTimePicker(...)` opens a date picker then a 24-hour time picker and stores `YYYY-MM-DD HH:mm` in UTC.
- Date/date-time edit texts are clickable but not focusable/editable (`inputType="none"`, `cursorVisible=false`), with calendar end icons; tapping the field or icon opens the picker.
- Applied to:
  - Trip editor departure and return fields (date + time).
  - Entry editor expense `incurredAt` and sale `soldAt` fields (date + time).
  - Trips filter sheet From/To dates (date-only, already picker; clear icons preserved).
  - Sample form date field (date-only).
- Existing UTC parsing/validation stays in ViewModels and SavedState restoration; UI no longer allows malformed manually typed dates.

## 2. Performance work

- Home recent trips no longer use a nested `RecyclerView` inside `NestedScrollView`; it inflates lightweight `item_trip` rows into a vertical container and only rebuilds when the recent trip list actually changes.
- `HomeViewModel` shares a single trips flow and a single profile flow instead of collecting trips twice; only Owners collect per-trip financial summaries (Captains skip those extra queries).
- List RecyclerViews (`tripList`, `vesselList`, `entryList`) call `setHasFixedSize(true)` to avoid unnecessary re-measure passes.
- Removed Home toolbar/sync-status views and redundant navigation work; Trip detail sync uses pull-to-refresh instead of continuous sync UI.
- Kept rendering state-driven and cached for unchanged lists (`DiffUtil` adapters on list screens, cached recent-trip rows on Home).
- Note: debug builds still carry JIT/verification overhead on first launch after install; use a release build for final presentation if further smoothness is needed.

## 3. Home page updates

- Removed the top **CatchLog** toolbar from Home (hero starts directly with role/workspace/business/avatar).
- Removed the Home sync status pill/button and Home attention-card navigation; Sync controls now lives in **Profile → Session → Sync controls**.
- Added **Owner-only money card**:
  - Total estimated result across all accessible trips (`Space Grotesk` hero figure).
  - Total revenue and total operating costs in business currency (`DZD` etc.).
  - Uses existing `ReportRepository` per-trip summaries; Captains skip this query/card.
- Added **pull-to-refresh** `SwipeRefreshLayout` on Home that calls `SyncRepository.syncNow()` through `SyncViewModel`, showing refresh indicator/snackbar feedback and respecting offline guards.
- Kept stats grid, attention card (non-clickable), featured trip card, and recent trips list.

## 4. Currency dropdown on signup

- Signup Owner currency field changed from free text to a Material 3 exposed dropdown (`MaterialAutoCompleteTextView`) backed by `supported_currencies`:
  `DZD, EUR, USD, MAD, TND, SAR, AED, GBP`.
- `AuthFlowTest` now selects `DZD` from the popup instead of typing; ViewModel validation/uppercasing stays intact.

## 5. Trip detail redesign

- Top dark card now combines:
  - Trip reference and status pill.
  - Financial estimate (result, revenue, operating costs, counts/weight) — all previous money-card information.
- Removed inline sync label/button; added pull-to-refresh `SwipeRefreshLayout` calling `SyncRepository.syncNow()` with snackbar feedback.
- Horizontal scrollable `TabLayout` with 4 tabs: **Info · Catches · Expenses · Sales**.
  - **Info:** plain rows (Captain, Vessel, Departure, Return, Area, Notes, Submitted) directly on the page — no nested “Trip information” card — plus read-only notice/errors.
  - **Catches / Expenses / Sales:** embedded entry cards from `TripEntryRepository`; empty-state title/message per tab; Add button only when Captain can edit; tapping an entry opens the existing editor/read-only screen. Selected tab is saved across rotation and after returning from an editor.
- **App-bar actions:**
  - Owner: Export CSV icon action in the top app bar (no overflow menu; edit/delete not available).
  - Captain: three-dot overflow menu with **Edit**, **Export CSV**, **Delete** shown/enabled per role/status; no separate export icon.
  - Export progress/error states retained in the page.
- **Fixed bottom action bar:**
  - Captain Draft → **Start trip** fixed at the bottom (outside scroll).
  - Captain Active → **Submit trip** fixed at the bottom.
  - Hidden for Owner, Submitted, or loading.
- Conflict section remains visible above tabs with Keep local/Use server recovery.
- Entry-list routes (`EntryListFragment`) remain available in navigation for legacy/deep-link use; Trip detail now uses the embedded tabs.

## 6. Tests and verification

- JVM: **124 tests, 0 failures** (HomeViewModelTest verifies shared data, money totals, stats, attention, recent/featured trips).
- Instrumented API 37 emulator: **96 tests, 0 failures, 0 skipped**:
  - Updated Catch/Expense/Sale workflow tests to use embedded tabs and `detailAddEntryButton`.
  - New `TripCrudTest.tripEditorDateFieldsOpenDateThenTimePickers` verifies date picker → time picker chain on trip editor.
  - Updated `TripCrudTest`/`TripExportTest` for Owner export app-bar action and Captain overflow (Edit/Export/Delete), fixed bottom Start/Submit, and tab Info text.
  - Updated `SyncScreenTest`/`AppShellTest` to reach Sync controls via Profile; Home no longer has sync button/status.
  - `AuthFlowTest` selects DZD from the currency dropdown.
  - `HomeDashboardTest` verifies Owner money card, stats, attention text, featured/recent trips, bottom navigation, and bottom bar hidden on details.
- `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` pass.
- Manual emulator visual checks: Owner Home (money card/stats, no top wordmark or sync pill), Owner Trip detail (top card + 4 tabs, app-bar export), Captain Trip detail (three-dot overflow + fixed Start trip), Trips filter sheet/date picker, Home pull-to-refresh layout.
