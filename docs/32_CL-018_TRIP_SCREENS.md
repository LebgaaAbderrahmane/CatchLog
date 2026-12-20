# CL-018 — Fishing Trip XML CRUD Screens

| Item | Value |
|---|---|
| Issue | `CL-018` — Build fishing trip XML CRUD screens (`#12`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-018-trip-screens` |
| Dependencies | `CL-010`, `CL-017` |

## Delivered

- Wired `TripRepository`, `TripEntryRepository`, `ReportRepository` into `AppContainer`/`DefaultAppContainer` (Room repositories) and fake test container.
- Added Trips navigation from the main landing for both roles.
- `TripListFragment`/ViewModel + adapter:
  - Flow-backed trip list for Owner (all business trips) and Captain (assigned trips only); empty/loading states; Captain-only New trip action.
- `TripEditorFragment`/ViewModel:
  - Create/edit metadata with active same-business vessel dropdown, UTC departure/return text (`YYYY-MM-DD HH:mm`), optional general area/notes, read-only reference/status/Captain metadata on edit.
  - Domain `TripValidator` plus strict UTC date/time parsing; inline validation for vessel, required/malformed dates, date-order range, and optional text limits.
  - Rotation-safe ViewModel state, disabled/progress saving, duplicate-submit guard, one-time Saved event, server/repository error preservation.
- `TripDetailFragment`/ViewModel:
  - Role/status-aware capabilities: assigned Captain can edit Draft/Active, delete Draft (confirmation), start Draft, submit Active; Owners and Submitted trips are read-only; other Captains receive unavailable/empty states.
  - Displays reference, status, Captain snapshot, vessel name, departure/return, area/notes, submitted time, and read-only explanation.
  - Shows live financial estimate from `ReportRepository` with exact minor-unit/gram formatting via `DisplayFormat` and entries placeholder for later entry workflows.
  - Start/submit hooks call `TripRepository`; missing catch/sale submission and invalid state failures surface clear messages; Delete confirmation tombstones trip + children through repository and returns once.
- Added common display/date-time parsing helpers and unit/instrumented test coverage (`TripViewModelsTest`, `TripCrudTest`).

## Verification

- `:app:testDebugUnitTest` passed (trip editor/detail validation, lifecycle, read-only/role, deletion, other-Captain isolation, display/date formatting).
- `:app:compileDebugAndroidTestKotlin` passed with Captain create/edit/rotate/start/submit, Owner read-only, other-Captain empty, and Draft delete confirmation tests.

## Out of scope

Entry editors, final search/filter/sort controls, maps/GPS/weather/photos, simultaneous editing, and CSV export (subsequent issues).
