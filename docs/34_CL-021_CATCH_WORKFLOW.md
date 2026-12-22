# CL-021 — Offline Catch-Entry Workflow

| Item | Value |
|---|---|
| Issue | `CL-021` — Implement the offline catch-entry workflow (`#15`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-021-catch-workflow` |
| Dependencies | `CL-018`, `CL-020` |

## Delivered

- Entry navigation from trip detail (`Catches (count)` button) into a Flow-backed catch list and add/edit/delete editor using `TripEntryRepository`.
- `EntryListFragment`/ViewModel + adapter shows species, integer-gram weight formatted in kg, optional quality grade/notes, loading/empty states, and add action only for the assigned Captain on Draft/Active trips.
- `EntryEditorFragment`/ViewModel (catch type):
  - Required species (1–80), required positive integer grams with clear `REQUIRED` / `INVALID_FORMAT` / `OUT_OF_RANGE` field errors, optional quality grade (max 32) and notes (max 500) via `EntryValidator`/contract.
  - Rotation-safe form state, inline error clearing, disabled/progress states, duplicate-submit guard, and one-time Saved/Deleted events.
  - Delete requires confirmation and uses repository tombstone; Owner and Submitted-trip read-only displays disable fields and hide save/delete.
  - Repository `Validation`, `InvalidTripState`, `PermissionDenied`, `NotFound`, auth/network, and unexpected failures map safely to inline/screen messages.
- All business writes go through `TripEntryRepository` (Room/fake) with UUID/PENDING sync metadata and tombstones; UI never touches SQL/Supabase.
- Added unit tests (`EntryViewModelsTest`) and instrumented `CatchWorkflowTest`.

## Verification

- `:app:testDebugUnitTest` passed (catch create/edit/delete, validation boundaries, PENDING state, Owner/Submitted read-only, other-Captain isolation, list updates).
- `:app:compileDebugAndroidTestKotlin` passed (captain validation/rotation/create/edit/delete, owner read-only, submitted read-only).

## Out of scope

Photos, species master data, quota/regulatory checks, inventory reconciliation, owner edits, and entries after submission.

## Update — Fish species dropdown (PR #64)

- Catch species is now selected from a locked Material dropdown backed by the 28-species `FishSpeciesCatalog` with bundled icons, replacing free-text entry.
- Domain validation/storage remains species-name based and unchanged for existing/legacy records; the dropdown is a UI restriction, not a schema change.
- See [Fish Species Dropdown](47_FISH_SPECIES_DROPDOWN.md) for catalog/icon architecture, sale filtering, and verification.
