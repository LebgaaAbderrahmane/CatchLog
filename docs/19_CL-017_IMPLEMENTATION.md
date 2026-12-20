# CL-017 — Offline Trip Repository and Lifecycle Implementation Record

| Item | Value |
|---|---|
| Issue | `CL-017` — Implement the offline trip repository and lifecycle model (`#11`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Implemented on feature branch; pending PR review/merge |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |
| Branch | `feature/CL-017-trip-repository` |

## Dependency / interface-first exception

`CL-012` (Role B membership/auth) remains open. This work uses the narrow `MembershipProvider` boundary introduced by `CL-015`, and reads the Captain's cached `Profile` from `ProfileDao` to capture `captainNameSnapshot`. Role B's `CL-012` must supply the production membership provider and profile cache.

## Delivered

### Shared reference and domain rules

- `domain/common/TripReference.kt` — shared `newTripReference(departureAt, id)` generating `TR-YYYYMMDD-XXXXXX` from the UTC departure date and first six UUID characters; fakes now use this same function instead of duplicating it.
- `domain/validation/TripValidator.kt`:
  - `validate(TripInput)` trims/validates vessel, departure/return dates, general area (≤120), notes (≤1000), and blanks optional fields to `null`;
  - `validateStoredTrip(trip, vesselIsActiveInBusiness)` re-checks vessel activity, assigned Captain presence, required departure timestamp, and date order before transitions;
  - `validateSubmissionEntries(catchCount, saleCount)` requires at least one catch and one sale.
- `domain/usecase/TripAccessRules.kt` — pure access and status rules:
  - Owner reads all nondeleted trips in the business; Captain reads only assigned, nondeleted trips in the same business;
  - Owners receive `PermissionDenied` for mutations; other Captains/inaccessible records return `NotFound`;
  - Draft/Active metadata and child mutations allowed only for assigned Captain;
  - Draft-only deletion; start only from Draft; submit only from Active; Submitted is immutable.

### Room trip persistence

- `data/repository/RoomTripRepository.kt` implements `TripRepository`:
  - observable Owner/Captain-scoped lists using `TripDao`, combined with active vessel names for search;
  - `TripQuery` support: trimmed case-insensitive search across reference, area, notes, vessel name; status, inclusive departure range, optional vessel filter; deterministic sorting newest/oldest/recently-updated with trip UUID tie-break;
  - `createTrip`: Captain only; validates fields; requires active same-business vessel; captures Captain ID + profile name snapshot; generates immutable reference; starts Draft with `PENDING` metadata;
  - `updateTrip`: assigned Captain only; scoped lookup; Draft/Active only; validates fields/vessel; updates only metadata fields and sync state/timestamp; preserves reference/Captain/business/created/remote metadata;
  - `deleteDraftTrip`: assigned Captain only; Draft only; tombstones trip + all nondeleted catch/expense/sale children in one transaction with `PENDING` state;
  - `startTrip`: assigned Captain only; Draft only; re-validates stored trip/vessel/date rules; sets Active;
  - `submitTrip`: assigned Captain only; idempotent for already Submitted (no new dirty transition); Active only; validates stored trip, at least one catch and sale; sets Submitted + `submittedAt`;
  - all mutations run inside `TransactionRunner`; expected failures return `AppResult.Failure`, unexpected failures map to `Unexpected`.
- `data/local/dao/Daos.kt` — added `getActiveByTrip` suspend queries for catch entries, expenses, and sales used for submission checks and draft tombstone cascades.
- `data/fake/FakeHelpers.kt` / `FakeVesselAndTripRepositories.kt` — use shared production `newTripReference`; no behavior change to fakes.

## Verification

### JVM unit tests

- `TripRulesTest` — **6 tests, 0 failures**:
  - trims valid input and blanks optional fields;
  - required/range/date/limit validation errors;
  - stored-trip vessel/Captain/timestamp/date-order validation;
  - submission requires catch + sale;
  - read scope for Owner/Captain/other Captain/other business/tombstones;
  - actor and status matrix for every trip transition operation.
- Existing `FakeRepositoriesTest` (4 tests) and `VesselValidatorTest` (3 tests) continue to pass.
- Total JVM tests: **13 tests, 0 failures**.

### Room instrumented tests on `emulator-5554` (API 37)

`RoomTripRepositoryTest` — **7 tests started/finished, 0 failures**:

1. `captainCreatesDraftAndItSurvivesReopenThenUpdatesMetadata` — file DB reopen persistence, exact reference, Captain snapshot, metadata update preserving immutable fields.
2. `ownersReadOnlyAndAnotherCaptainGetsNotFound` — Owner read-only, other Captain scope isolation, unauthenticated handling.
3. `querySupportsSearchFiltersSortingAndBusinessCaptainScope` — search/filter/sort/date/vessel scope, business isolation, tombstone exclusion.
4. `startAndSubmitLifecycleEnforcesValidationAndIdempotence` — start, repeat start rejection, catch/sale requirements, submit, idempotent re-submit, Submitted immutability.
5. `invalidVesselsAndCorruptedStoredTripAreRejectedOnStart` — missing/cross-business/deleted vessels, invalid input date order, corrupted stored trip checks.
6. `deletingDraftTombstonesTripAndChildrenAndRejectsActiveTrip` — cascading Draft tombstones with `PENDING` metadata; Active deletion rejected.
7. `failedDraftDeleteRollsBackTripAndChildren` — forced failure maps to `Unexpected`; trip and child remain untouched.

### Build gates

- `:app:testDebugUnitTest` — passed (13 tests).
- `:app:assembleDebug` — passed.
- `:app:lintDebug` — passed.
- `:app:assembleDebugAndroidTest` — passed.
- Targeted connected `RoomTripRepositoryTest` — 7 tests, 0 failures.
- GitHub CI is pending the PR run.

## Scope boundary / follow-up

- Trip XML screens are Role B's `CL-018`; `RoomTripRepository` is ready for ViewModels/fakes.
- `CL-020` remains responsible for state-derived UI wiring/confirmation/error presentation in screens and completing the full permission-matrix regression evidence; repository start/submit and shared transition rules are in place here so it does not duplicate them.
- Entry CRUD (`CL-021`–`CL-023`) still belongs to Role B; submission checks only read existing catch/sale rows and draft deletion tombstones any existing children.
- No GPS/maps/weather, multi-Captain writers, submitted deletion, Supabase sync, or field-level conflict resolution here.
