# CL-015 — Offline Vessel Repository Implementation Record

| Item | Value |
|---|---|
| Issue | `CL-015` — Implement offline vessel data and domain operations (`#9`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Implemented on feature branch; pending PR review/merge |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |
| Branch | `feature/CL-015-vessel-repository` |

## Dependency / interface-first exception

`CL-015` lists `CL-012` (Role B business membership) as a dependency. `CL-012` is still open, so this change uses the agreed interface-first exception:

- `domain/common/MembershipProvider.kt` defines the narrow boundary:
  - `ActiveMembership(userId, businessId, role)`
  - `observeMembership(): Flow<ActiveMembership?>`
  - `currentMembership(): ActiveMembership?`
- `RoomVesselRepository` consumes that boundary. Role B's `CL-012` / session implementation must supply the production `MembershipProvider` from the authenticated session and cached membership (returning `null` when signed out or unassigned).
- The scope does not add session implementation, Supabase Auth, or business-membership screens; those remain Role B's issues.

## Delivered

- `domain/common/MembershipProvider.kt` — membership/session boundary for local repositories.
- `domain/common/RepositoryResult.kt` — maps unexpected exceptions to `AppError.Unexpected`, rethrows coroutine cancellation.
- `domain/validation/VesselValidator.kt` — pure validation of `VesselInput`:
  - trims required/optional text;
  - blank optional fields become `null`;
  - name 1–80 chars, registration number max 40, notes max 500;
  - returns field-specific `FieldError` with contract `ValidationCode`.
- `data/local/dao/Daos.kt` — added case-insensitive active duplicate lookups:
  - `findActiveByName(businessId, vesselName)`
  - `findOtherActiveByName(businessId, vesselName, excludeVesselId)`
- `data/repository/RoomVesselRepository.kt` — Room-backed `VesselRepository`:
  - observable active list/detail scoped to the current membership business via `flatMapLatest`;
  - `createVessel` (Owner only): validates input, rejects case-insensitive duplicate names in the same business, generates UUID, writes `syncState = PENDING`, `lastSyncError = null`, `createdAt = localUpdatedAt = now`, `deletedAt = null`;
  - `updateVessel` (Owner only): scoped active lookup first (`NotFound` if missing/deleted/other business), validates fields and duplicate excluding itself, updates text/timestamps/sync state, preserves `createdAt`/`remoteUpdatedAt`;
  - `deleteVessel` (Owner only): scoped active lookup, checks `TripDao.countActiveByVessel`; returns `AppError.VesselInUse` with no changes when referenced; otherwise tombstones (`deletedAt = now`) with `syncState = PENDING`;
  - Captains can read active vessels in their business, but all writes return `AppError.PermissionDenied`;
  - unauthenticated/unassigned memberships return `AuthenticationRequired` for writes and emit empty reads;
  - mutation and sync-state changes execute inside `TransactionRunner` transactions; expected failures return `AppResult.Failure`, unexpected failures return `AppError.Unexpected`.
- `app/src/test/java/com/lebgaa/catchlog/domain/validation/VesselValidatorTest.kt` — 3 JVM tests.
- `app/src/androidTest/java/com/lebgaa/catchlog/data/repository/RoomVesselRepositoryTest.kt` — 5 Room/repository tests.

## Verification

### JVM unit tests

`VesselValidatorTest` (3 tests, 0 failures):

- Trims valid input and turns blank optional fields into `null`.
- Reports required name, oversized registration number, and oversized notes as `FieldError` values.
- Rejects a name longer than 80 characters.

Existing `FakeRepositoriesTest` (4 tests, 0 failures) continues to pass.

### Room instrumented tests on `emulator-5554` (API 37)

`RoomVesselRepositoryTest` — 5 tests started/finished, 0 failures:

- `ownerCrudSurvivesReopenAndTombstoneIsExcluded` — file database close/reopen persistence, Owner CRUD, PENDING metadata, tombstone exclusion, hard field checks.
- `captainCanReadActiveVesselsButEveryWriteIsDenied` — Captain read access and `PermissionDenied` for create/update/delete, with unchanged data.
- `duplicateNamesAreCaseInsensitiveOnlyWithinTheSameBusiness` — case-insensitive duplicate validation in one business, same name allowed in another business, scoped lists.
- `referencedVesselDeleteIsBlockedWithoutChangingVesselOrTrip` — `VesselInUse`, vessel/trip unchanged.
- `validationAndUnexpectedTransactionFailuresAreSafeAndLeaveNoPartialUpdate` — combined field validation, forced transaction failure mapping to `Unexpected`, rollback leaves original vessel intact.

Build gates run locally:

- `:app:testDebugUnitTest` — passed (7 unit tests total: 4 fake + 3 validator).
- `:app:assembleDebug` — passed.
- `:app:lintDebug` — passed.
- `:app:assembleDebugAndroidTest` — passed.
- Targeted connected Room test class — 5 tests, 0 failures.

GitHub CI runs on the PR; final status is in the PR checks.

## Scope boundary / follow-up

- Vessel XML screens (`CL-016`) remain Role B's issue; `RoomVesselRepository` is ready for ViewModels/fakes.
- `CL-012` must provide the real `MembershipProvider` or equivalent adapter using session + cached profile; do not pass user/business/role from the UI.
- Trip repository/lifecycle (`CL-017`) uses the same vessel DAO/reference rules; trip deletion guard relies on `TripDao.countActiveByVessel`.
- No Supabase sync mutation occurs here; records only become `PENDING` for later `CL-027`.
