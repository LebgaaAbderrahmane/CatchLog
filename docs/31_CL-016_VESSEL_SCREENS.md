# CL-016 — Vessel XML CRUD Screens

| Item | Value |
|---|---|
| Issue | `CL-016` — Build vessel XML CRUD screens (`#10`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-016-vessel-screens` |
| Dependencies | `CL-010`, `CL-015` |

## Delivered

- Wired `VesselRepository` into `AppContainer`/`DefaultAppContainer` using `RoomVesselRepository` and added a Vessels entry on both role landings.
- `VesselListFragment`/`VesselListViewModel` + RecyclerView adapter:
  - Observes `VesselRepository.observeVessels()` with active-only rows and immediate Flow updates.
  - Shows loading/empty states via `ScreenStateView`; Owners see **Add vessel**; Captains get read-only list.
- `VesselDetailFragment`/`VesselDetailViewModel`:
  - Displays vessel name, registration, and notes with loading/unavailable states.
  - Owner-only Edit/Delete controls; Captain detail has no mutation actions.
  - Delete requires an explicit confirmation dialog naming the vessel; `VesselInUse` shows a clear explanation and leaves vessel/trips unchanged.
- `VesselEditorFragment`/`VesselEditorViewModel`:
  - Single form for create/edit via optional `vesselId` argument.
  - Domain `VesselValidator` inline errors, error clearing on edit, preserved input on validation/repository failure/rotation, disabled/progress submission, and one-time Saved navigation event preventing duplicate creation.
  - Offline writes flow through the local repository immediately.
- Added navigation routes, strings, accessibility content descriptions, 48dp targets, and unit/instrumented tests (`VesselViewModelsTest`, `VesselCrudTest`).

## Verification

- `:app:testDebugUnitTest` passed including vessel ViewModel validation/create/edit/detail/delete/in-use tests.
- `:app:compileDebugAndroidTestKotlin` passed with Owner CRUD/rotation/duplicate-name/referenced-delete and Captain read-only instrumentation tests.

## Out of scope

Vessel analytics, photos/maps/maintenance, bulk import, swipe delete, and direct Supabase calls from UI.
