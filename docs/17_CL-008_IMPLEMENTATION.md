# CL-008 — Room Foundation Implementation Record

| Item | Value |
|---|---|
| Issue | `CL-008` — Create the Room database and repository foundation (`#2`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Implemented on feature branch; pending PR review/merge |
| Contract baseline | `docs/16_MVP_CONTRACT.md` (merged PR #33) |
| Branch | `feature/CL-008-room-foundation` |

## Delivered

### Pure domain contract and result/error layer

- `domain/model/Enums.kt` — `UserRole`, `TripStatus`, `TripSort`, `ExpenseCategory`, `SyncState`, `SyncErrorCode`, `ConflictResolution`.
- `domain/model/Models.kt` — `SessionState`, `UserProfile`, `Business`, `Vessel`, `Trip`, `CatchEntry`, `Expense`, `Sale`, `CaptainInvite`, `TripEntries`, `TripFinancialSummary`, `TripReportSnapshot`, `SyncStatus`, `SyncSummary`.
- `domain/model/Inputs.kt` — the canonical input data classes (`OwnerRegistrationInput`, `CaptainRegistrationInput`, `ProfileUpdateInput`, `DeleteAccountInput`, `VesselInput`, `TripInput`, `TripQuery`, `CatchInput`, `ExpenseInput`, `SaleInput`).
- `domain/result/AppResult.kt` — `AppResult<T>`, `AppError`, `FieldError`, `ValidationCode`, `TripOperation`.
- `domain/repository/Repositories.kt` — seven interfaces: `AuthRepository`, `BusinessRepository`, `VesselRepository`, `TripRepository`, `TripEntryRepository`, `ReportRepository`, `SyncRepository`.
- `domain/common/TransactionRunner.kt` — platform-independent atomic write boundary.

### Room persistence layer

- `data/local/entity/Entities.kt` — seven entities and snake_case columns matching the contract:
  - `profiles`, `businesses`, `vessels`, `trips`, `catch_entries`, `expenses`, `sales`.
  - UUID string primary keys, UTC milliseconds, integer minor-unit money and grams, enum conversion, common sync metadata.
  - `deleted_at` tombstones on operational tables only.
  - Foreign keys: `trips.vessel_id -> vessels.id`; `catch_entries/expenses/sales.trip_id -> trips.id` (NO_ACTION; no hard-delete cascade).
  - Indices for business scope, Captain/status/departure, tombstone filtering, entry-parent lookup, and unique `businesses.owner_id`.
- `data/local/Converters.kt` — enum converters for Room.
- `data/local/dao/Daos.kt` — seven DAOs:
  - Profile/Business observe/get/upsert/clear.
  - Vessel active list/detail, internal get, upsert/clear.
  - Trip owner/captain active queries, detail, active-vessel reference count, upsert/clear.
  - Catch/Expense/Sale active-by-trip queries, internal get, upsert/clear.
  - All visible list queries exclude tombstones; trip/entry queries preserve business and Captain scope.
- `data/local/CatchLogDatabase.kt` — version 1 database, `exportSchema = true`, all entities/converters/DAOs, `DATABASE_NAME = "catchlog.db"`.
- `data/local/RoomTransactionRunner.kt` — `RoomDatabase.withTransaction` implementation of `TransactionRunner`.
- `data/local/EntityMappings.kt` — domain/entity bi-directional mappers.
- `app/schemas/.../1.json` — exported Room v1 schema checked into Git:
  - tables: profiles (10 fields), businesses (9), vessels (11), trips (18), catch_entries (13), expenses (13), sales (14);
  - indices: profiles 1, businesses 1, vessels 2, trips 6, catch_entries 3, expenses 3, sales 3;
  - foreign keys: trips 1, catch_entries 1, expenses 1, sales 1.

### Deterministic fakes for UI development

- `data/fake/FakeCatchLogStore.kt` — injectable clock/ID factory, in-memory state flows, pending/conflict counts, scoped access helpers, sync simulation.
- `FakeAuthRepository`, `FakeBusinessRepository`, `FakeVesselRepository`, `FakeTripRepository`, `FakeTripEntryRepository`, `FakeReportRepository`, `FakeSyncRepository`.
- Fakes implement the exact contract interfaces and basic permission/validation/status behavior so Role B can build screens and error states before real Room repositories are implemented in the feature issues.
- The fake trip-reference bug found by tests was fixed: `TR-YYYYMMDD-XXXXXX` now uses the UTC local date only (no `Z` suffix).

## Tests and verification

### JVM unit tests — `FakeRepositoriesTest` (4 tests, 0 failures)

- `ownerCreatesVesselsButCannotCreateTrips` — role permissions, duplicate-name validation, delete filtering, Owner `PermissionDenied` for trip creation.
- `captainCreatesTripEntriesSummarizesAndSubmits` — trip creation/start, catch/expense/sale CRUD, exact summary (`5000 − 1000 = 4000`), submit, idempotent resubmit, immutable submitted entries.
- `captainCannotWriteVesselsAndReferencedVesselDeleteIsBlocked` — Captain write denial, `VesselInUse` referenced-delete guard.
- `syncMarksPendingRecordsCleanAndOfflineSyncKeepsWorkPending` — offline sync failure retains pending state; online sync marks records clean and sets `remoteUpdatedAt`.

### Room instrumented tests — `CatchLogDatabaseTest` (4 tests, 0 failures on emulator)

Run on `emulator-5554` (Pixel 6 Pro AVD, Android API 37):

- `requiredTablesAndInitialDaoDataSurviveDatabaseReopen` — all seven tables exist; Profile/Business/Vessel/Trip/Catch/Expense/Sale persist; file database closes and reopens with records intact.
- `foreignKeysRejectOrphansAndTombstonesAreExcluded` — trip with missing vessel and catch with missing trip violate foreign keys; tombstoned vessels/trips/catches are excluded from DAO flows/counts.
- `transactionRunnerCommitsTogetherAndRollsBackOnFailure` — business row + `syncState = PENDING` commit together; forced failure rolls both back to prior values.
- `forcedFailureRollsBackParentTripChildAndDirtyMetadata` — trip + catch `PENDING` writes roll back completely on forced failure; existing vessel stays `CLEAN` with original timestamp.

### Commands run

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
  ./gradlew --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest

JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
  ./gradlew --no-daemon :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.lebgaa.catchlog.data.local.CatchLogDatabaseTest
```

Results (recorded before final commit; rerun on PR CI):

- Debug APK assembled, lint passed, unit tests (4) passed, androidTest APK assembled.
- Room instrumented class: 4 tests started, 4 finished, 0 failures.
- Generated Room v1 schema exported at `app/schemas/com.lebgaa.catchlog.data.local.CatchLogDatabase/1.json`.

## Scope boundary / follow-up

- This issue implements the shared Room schema, DAO foundation, repository interfaces, mappings, transaction runner, and deterministic fakes.
- Feature-specific Room repository implementations, validation/state use cases, and Supabase sync are owned by the later issues (`CL-015`, `CL-017`, `CL-020`, `CL-024`, `CL-027`, `CL-029`, etc.).
- `CL-007`'s Android shell/baseline tests remain Role B's issue; the existing `MainActivityTest` is not part of this Room test run.
- `docs/14_VALIDATION_LOG.md` should be updated with final regression evidence after feature PRs merge.
