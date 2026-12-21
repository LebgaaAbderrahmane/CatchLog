# Harbor Ledger Follow-up — Bottom Navigation, Home Stats, and Trip Filter Sheet

| Item | Value |
|---|---|
| Scope | Follow-up UX refinement on the Harbor Ledger redesign (same PR #62 branch) |
| Changes | Bottom navigation, stats-driven Home, filter bottom sheet with date pickers, removal of Home hero wave lines |
| Verification | 124 JVM tests, 95 instrumented tests, lint, debug APK and androidTest APK pass |

## 1. Bottom navigation

- Added a Material 3 `BottomNavigationView` in `activity_main.xml` with four destinations: **Home**, **Trips**, **Vessels**, **Profile**.
- Destination IDs for Trips, Vessels and Profile reuse existing action IDs (`tripsButton`, `vesselsButton`, `profileButton`) so navigation semantics and existing selectors stay stable. Home uses `navHome`.
- Visible only on top-level destinations (`mainPlaceholderFragment`, `tripListFragment`, `vesselListFragment`, `profileFragment`); hidden on auth, session gate, sync, invite, delete account, detail and editor screens.
- Selecting a top-level destination pops back to the Home root before navigating so Back returns to Home predictably; Profile remains reachable from any top-level tab.
- Selected item styling uses a teal icon/label and Sea Glass active indicator pill; labels are always shown (`labelVisibilityMode="labeled"`).
- Removed the large operations tile grid from Home. **Invite a Captain** is now an Owner-only action row in Profile (hidden for Captains and unassigned users).
- Sync controls remain reachable from the clickable sync status pill in the Home hero (and from the Home attention card when something needs review).

## 2. Home dashboard — stats and important information

- Added `HomeViewModel` (`ui/main/HomeViewModel.kt`) combining:
  - accessible trips (`TripRepository`, recently updated),
  - vessels (`VesselRepository`),
  - business currency/name (`BusinessRepository`),
  - profile name/role (`AuthRepository`),
  - sync status (`SyncRepository`),
  - pending change count (`PendingChangesRepository`),
  - connectivity (`ConnectivityMonitor`).
- Home now displays:
  - Navy hero with role chip, workspace title, dynamic business name + currency (`Atlantic Fleet · DZD`), initials avatar and clickable sync status pill.
  - **No SVG tide lines** in the Home hero (removed as requested).
  - **At a glance** 2×2 stat grid: total trips with draft/submitted breakdown, active trips, fleet vessel count, and waiting-to-sync local changes.
  - **Attention card** when offline, conflicts exist, sync has an error, or pending changes are waiting; tapping opens Sync controls. Hidden when everything is clean.
  - **Featured trip card** for the active trip (falling back to latest draft/submitted), showing status pill, reference, vessel and departure; tapping opens Trip detail.
  - **Recent trips** list (up to three) and empty explanation.
- Top 2×2 dashboard tiles (Trips/Vessels/Invite/Profile) were removed from Home; navigation is via the bottom bar.

## 3. Trips page — filter sheet and date pickers

- Search field and an icon **Filter** button now sit side by side at the top of the Trips page; all status/date/vessel/sort controls were moved off the page into a Material `BottomSheetDialog`.
- Filter button shows a small amber badge and updated accessibility description when sheet filters are active.
- Bottom sheet contains:
  - single-select pill status chips (All / Draft / Active / Submitted),
  - **From date** and **To date** fields that open the native Android date picker (UTC calendar, date-only, `YYYY-MM-DD`), plus end-icon clear actions,
  - vessel dropdown populated from active vessels,
  - pill sort chips (Newest / Oldest / Recently updated),
  - Clear filters and an Apply button showing the live result count (`Show N trips`).
- Changes apply live through the existing `TripListViewModel` (including SavedStateHandle restoration); the page shows result count, active filter summary text, and a Clear filters shortcut when filters/search are active.
- Removed inline status/date/vessel/sort controls from the main list; search hint shortened to fit beside the filter button.
- Validation logic for date range remains in `TripListViewModel`; UI prevents malformed manual date text by using the date picker.

## 4. Tests and verification

- New JVM test `HomeViewModelTest`: verifies business data, initials, trip breakdown, vessel/active/pending/conflict counts, featured trip, recent trips, offline state and clean recovery.
- New instrumented test `HomeDashboardTest`: verifies Home stats, pending attention text, featured trip, Recent trips, bottom navigation presence, top-level navigation, and bottom bar hiding on Trip detail.
- Updated tests for the new navigation/invite location:
  - Toolbar-title matchers used where bottom-nav labels duplicate page titles.
  - `OwnerInviteTest` now opens Profile and clicks the Owner-only Invite row; Captain Profile hides it.
  - `TripSearchFilterTest` now exercises the filter button/sheet, status selection, rotation persistence, date-picker open/cancel, and clear filters.
  - `TripSearchFilterTest` no-results/empty flows remain covered.
- Results:
  - JVM: **124 tests, 0 failures**
  - Connected API 37 emulator: **95 tests, 0 failures, 0 skipped**
  - `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` passed.
- Manual emulator checks: Home dashboard (stats/featured/recent/bottom nav), Trips list with search + filter button, filter bottom sheet, date picker selection updating results and filter summary.
