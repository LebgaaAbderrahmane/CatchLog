# CL-020 — Offline Trip Entry Repository and Single-Writer Guards

| Item | Value |
|---|---|
| Issue | `CL-020` — Enforce trip activation, submission, and single-writer guards (`#14`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Data/domain entry slice implemented; issue remains open for the CL-018 UI action wiring |
| Branch | `feature/CL-020-trip-entry-repository` |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |

## Delivered

### Domain validation (`domain/validation/EntryValidators.kt`)

- `EntryValidator.validateCatch`, `validateExpense`, and `validateSale` return typed `Valid`/`Invalid` results using canonical `FieldError` and `ValidationCode` values.
- Trims required `species`; rejects blank species and lengths over 80 with `REQUIRED` / `TOO_LONG`.
- Trims optional `qualityGrade` (≤32), catch `notes` (≤500), expense `note` (≤300), and `buyerName` (≤80); blank optional text becomes `null`.
- Rejects non-positive `weightGrams`, `amountMinor`, `totalAmountMinor`, `incurredAt`, and `soldAt` with `OUT_OF_RANGE`.
- No Android, Room, or Supabase imports.

### Room repository (`data/repository/RoomTripEntryRepository.kt`)

- Implements all `TripEntryRepository` methods:
  - `observeEntries(tripId)` — combines cached membership, the active parent trip, and active catch/expense/sale flows; returns `TripEntries()` for missing, tombstoned, unauthenticated, other-business, or other-Captain scopes. Lists come from DAO ordering `created_at ASC, id ASC`, exclude tombstones, and update reactively.
  - `addCatch` / `addExpense` / `addSale` — assigned Captain only; requires an editable (`DRAFT`/`ACTIVE`) parent trip; sets server-generated UUID, parent `businessId`/`tripId`, `createdAt = localUpdatedAt = now`, `remoteUpdatedAt = null`, `syncState = PENDING`, `lastSyncError = null`, `deletedAt = null`.
  - `update*` — resolves the entry by ID, then authorizes through the parent trip in the same transaction; preserves ID, parent IDs, `createdAt`, `remoteUpdatedAt`, and tombstones; updates only contract input fields plus `localUpdatedAt`, `PENDING`, and clears `lastSyncError`.
  - `delete*` — authorizes through the parent trip and writes a tombstone (`deletedAt = localUpdatedAt = now`, `PENDING`) in the same transaction without hard deletion.
- Authorization/check order matches the contract: authenticated session → Captain role → parent membership/record state → input validation.
  - Unauthenticated → `AuthenticationRequired`
  - Owner → `PermissionDenied` for every entry mutation, while `observeEntries` remains readable for all business trips.
  - Unrelated Captain / missing / tombstoned parent / mismatched `businessId` → `NotFound`
  - Submitted parent → `InvalidTripState(parentStatus, operation)` for add/edit/delete of all three entry types (state error wins over field validation)
- All writes run inside `TransactionRunner`; expected errors return `AppResult.Failure`; cancellation is rethrown and unexpected failures map to `Unexpected` via `runRepositoryResult`.

## Tests and verification

JVM unit tests (`EntryValidatorsTest` — 7 tests) cover normalization, boundaries, required/limit/range errors, and all three entry types.

Instrumented Room tests (`RoomTripEntryRepositoryTest` — 5 tests, API 37 emulator) cover:

1. Offline Captain add/update/delete with normalized fields, preserved immutable fields/`remoteUpdatedAt`, `PENDING` metadata, deterministic order, and tombstone exclusion/rejection of repeats.
2. Owner read-only access and `PermissionDenied` on every mutation; other Captain `NotFound`/empty; cross-business Captain; unauthenticated `AuthenticationRequired`/empty; all data intact.
3. Submitted trips rejecting every entry mutation with exact `InvalidTripState`, state errors beating invalid input, and active trips still validating normally.
4. Missing/tombstoned parent trips and cross-business corrupt entry rows returning `NotFound` without writes.
5. Validation failures and forced unexpected failures leaving persisted entries unchanged.

Verified locally:

```text
:app:testDebugUnitTest        — 60 tests, 0 failures
:app:lintDebug                — passed
:app:assembleDebug            — passed
:app:assembleDebugAndroidTest — passed
RoomTripEntryRepositoryTest   — 5 tests, 0 failures on emulator-5554 (API 37)
```

## Remaining scope for CL-020

- Role B `CL-018` trip screens do not exist yet; wiring state-derived start/submit/delete/read-only actions and pending-vs-confirmed-cloud messaging into those screens remains open.
- Role A `CL-026` repeats these authorization rules in Postgres RLS/RPCs.
