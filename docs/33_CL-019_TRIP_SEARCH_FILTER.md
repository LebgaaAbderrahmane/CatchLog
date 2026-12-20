# CL-019 — Trip Search, Filtering, and Deterministic Sorting

| Item | Value |
|---|---|
| Issue | `CL-019` — Add trip search, filtering, and deterministic sorting (`#13`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-019-trip-search-filter` |
| Dependencies | `CL-018` |

## Delivered

- Expanded `TripListViewModel` with a `TripFilterControls` state and `TripQuery` mapping:
  - Case-insensitive search over trip reference, general area, notes, and vessel name via repository query.
  - Status filter (All/Draft/Active/Submitted), optional vessel filter, inclusive UTC date range (`from` start-of-day through `to` end-of-day), and sort choices (`Newest`, `Oldest`, `Recently updated`).
  - Invalid date input shows inline format/range errors without crashing or applying malformed values.
  - `isEmpty` (no trips) and `hasNoResults` (filters active) are distinct states; `resultCount` and active-control state exposed.
  - Clear filters resets search, status, date range, vessel, and sort to the unfiltered newest-first list.
- Expanded `TripListFragment` XML with search field, status toggle group, date range fields, vessel dropdown, sort toggle group, result count, clear action, and separate empty vs no-results messages through `ScreenStateView`.
- Query state lives in the ViewModel so controls/results survive rotation; all data remains Room/repository-backed and offline.
- Added unit tests (`TripListFilterViewModelTest`) and instrumented `TripSearchFilterTest`.

## Verification

- `:app:testDebugUnitTest` passed: default ordering, case-insensitive search, vessel/notes/area matches, wildcard-like special text, status/vessel filters, inclusive date boundaries, combined filters, invalid date errors, deterministic tie sorting, recently-updated ordering, clear/reset, and empty vs no-results.
- `:app:compileDebugAndroidTestKotlin` passed with search/filter/error/rotation/reset/no-results/empty instrumentation tests.

## Out of scope

Server/full-text/fuzzy search, saved filters, financial-result sorting, species search, other businesses, and pagination.
