# Data Model and Synchronization

Exact field names, nullability, validation limits, repository interfaces, and error/result types are defined in the canonical **[MVP Contract](16_MVP_CONTRACT.md)**. This document explains the persistence relationships, trip rules, and synchronization behavior built from that contract.

## 1. Modeling rules

- IDs are client-generated UUID v4 strings, so offline records never depend on a server-generated ID. IDs never change.
- Domain/Room timestamps are UTC epoch milliseconds (`Long`); remote Postgres stores `timestamptz`. `createdAt` is the local creation time, `localUpdatedAt` is the last local write, and `remoteUpdatedAt` stores the server's authoritative `updated_at` timestamp from the last acknowledged pull/push.
- Every synchronized record carries `syncState` (`CLEAN`, `PENDING`, `SYNCING`, `ERROR`, or `CONFLICT`) and nullable `lastSyncError`. A record is dirty when `syncState != CLEAN`.
- Operational tables (`Vessel`, `Trip`, `CatchEntry`, `Expense`, `Sale`) use the `deletedAt` tombstone columns. Normal queries exclude tombstones; deletions are never inferred from missing rows during a pull. Profile and Business have no tombstones because account/business lifecycle uses dedicated server-side flows.
- Money is stored as signed 64-bit minor units with one business ISO currency code. The MVP supports one fixed, two-decimal currency per business and never converts currencies.
- Catch and sale weights are stored as integer grams. UI/CSV formatting may display kilograms with up to three decimal places.
- Every operational remote row carries `businessId`/`business_id` for direct RLS checks, even when it could be inferred through a parent.

## 2. Logical entities

The canonical field tables are in [MVP Contract §4](16_MVP_CONTRACT.md#4-entity-fields).

| Entity | Purpose |
|---|---|
| Profile | Cached current account profile and Owner/Captain membership (`businessId`, `role`) |
| Business | Business name and fixed currency; top-level data-isolation boundary |
| CaptainInvite | Remote-only single-use, expiring invitation validated during Captain registration |
| Vessel | Owner-managed boat selectable for trips; Captains read active vessels |
| Trip | Principal CRUD entity and single-writer boundary |
| CatchEntry | Recorded catch by species and integer-gram weight |
| Expense | FUEL, BAIT, ICE, or OTHER operating cost in integer minor units |
| Sale | Revenue record using species, grams, buyer text, total minor units, and sale time |

Room caches Profile, Business, Vessel, Trip, CatchEntry, Expense, and Sale. CaptainInvite is not cached locally in the MVP; creating an invitation and Captain registration require connectivity. There is no separate outbox table, incremental pull cursor, or pagination; a dirty record is the pending operation. Those are post-MVP scaling work.

## 3. Relationships and deletion behavior

- A Business has Profiles, Vessels, Trips, Invites, and all trip entries.
- A Trip belongs to one Vessel and one assigned Captain; entries belong to one Trip. Entry `businessId` must always equal the parent trip's `businessId`.
- `captainId` is required for Draft/Active trips. For Submitted history it may become null only after the Captain account is deleted; `captainNameSnapshot` preserves the readable Captain name.
- A Vessel cannot be deleted while any non-deleted Trip references it. Deletion is a tombstone and changes neither vessel nor trip data when blocked.
- Deleting an Owner's account deletes that business's operational data. Other Captain profiles become unassigned rather than having their Auth accounts deleted; they can still edit their profile, delete their own account, log out, or sign in but cannot access business data.
- Deleting a Captain account is blocked while that Captain has Draft/Active assigned trips. Once eligible, submitted business history remains readable with the Captain snapshot preserved and deleted user references cleared server-side.
- Draft trip deletion tombstones the trip and all non-deleted catch/expense/sale children in one Room transaction and marks them dirty. No physical hard-delete cascade is used for synchronized history. Submitted trips and their entries are never deletable through normal CRUD.

## 4. Trip state machine

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> ACTIVE: Start trip
    ACTIVE --> SUBMITTED: Submit complete trip
    DRAFT --> [*]: Tombstone
```

Rules:

1. Only the assigned Captain can edit a trip or mutate its entries. Owners are read-only for all operational trips and entries; another Captain cannot read or mutate the trip.
2. A Captain creates a Draft assigned to themselves. `tripReference`, `captainId`, `captainNameSnapshot`, `businessId`, and status are not editable through normal update input.
3. Draft and Active trip metadata (`vesselId`, `departureAt`, `returnAt`, `generalArea`, `notes`) is editable by the assigned Captain; entries can be added, edited, or deleted on Draft/Active trips.
4. Starting requires a valid active same-business vessel, a departure time, exactly one assigned Captain, and `returnAt >= departureAt` when `returnAt` is present.
5. Submission requires an Active trip with at least one non-deleted catch and at least one non-deleted sale, plus valid required fields. It sets `submittedAt`.
6. There are no backward transitions or post-submission corrections in the MVP. Submitted trips and all children are read-only for every role.
7. The backend repeats critical state/ownership checks through RLS/RPCs; client checks are only a usability aid.

## 5. Financial calculations

For one trip, excluding tombstoned entries:

```text
totalRevenueMinor          = sum(Sale.totalAmountMinor)
totalOperatingCostMinor    = sum(Expense.amountMinor)
estimatedResultMinor       = totalRevenueMinor - totalOperatingCostMinor
totalCatchWeightGrams      = sum(CatchEntry.weightGrams)
```

Entry counts (`catchCount`, `expenseCount`, `saleCount`) and `currencyCode` are included in `TripFinancialSummary`. Calculations use checked integer arithmetic. A zero result is valid, and a trip with no sales has zero recorded revenue and is not submittable. No labor, taxes, depreciation, or unpaid buyer balance is inferred.

Validation:

- Amounts must be positive at entry and range-checked before conversion; weight must be greater than zero.
- The app may warn if sold weight exceeds recorded catch weight for a species, but the MVP does not treat this as accounting-grade inventory validation.
- Formatting is performed only at the UI/CSV boundary. Catch inputs have no separate count field.

## 6. Query model

Trip list queries use `TripQuery` from the contract:

- Current business and, for Captains, current Captain ID come from the cached session/membership, not from caller input.
- `search` is trimmed case-insensitive text across `tripReference`, `generalArea`, `notes`, and related vessel name. Species-level search is post-MVP.
- Filters: optional `status`, inclusive departure-date range (`departureFrom`/`departureTo`), and optional vessel. Filters compose with AND.
- Sorting: `DEPARTURE_NEWEST`, `DEPARTURE_OLDEST`, or `RECENTLY_UPDATED`, with trip UUID as a deterministic tie-breaker.
- Every visible query excludes tombstones (`deletedAt IS NULL`); Captains see only trips assigned to themselves, Owners see all non-deleted business trips.

Pagination is added only if measured list performance requires it.

## 7. Synchronization protocol

### 7.1 Preconditions

Sync requires a valid authenticated session, an assigned business, network connectivity, and no account-deletion state. A Captain must never sync into a business different from the record's `businessId`.

### 7.2 Push order

1. Dirty Profile edits (Owner/Captain display name/phone).
2. Vessel inserts/updates and tombstones (`PENDING` or retryable `ERROR`).
3. Trip inserts/updates.
4. Catch, Expense, and Sale inserts/updates.
5. Child tombstones, then eligible Draft-trip tombstones.

`CLEAN` rows are skipped. A stale `SYNCING` row is reset to `PENDING` before a retry; `CONFLICT` rows are never pushed automatically.

The engine uses idempotent upserts by stable client UUID and expected remote timestamp. It never creates a new UUID during retry. PostgREST responses are mapped back to Room, updating `remoteUpdatedAt` and sync state. The only locally mutable Profile fields are `fullName` and `phone`; Business is a remote read-only cache in the MVP. Eligible pushes are `PENDING` plus retryable `ERROR` records; `CONFLICT` records are excluded until resolved.

### 7.3 Full-pull merge

1. Pull the current Profile and Business snapshot, then vessels, trips, and child records visible to the authenticated Owner business or own-Captain scope.
2. Apply rows idempotently in dependency order. Receiving the same row again is normal and must not create a duplicate.
3. Never overwrite a dirty local row silently. Preserve the local edit and mark a whole-trip conflict for diagnosis.
4. Apply clean remote changes and tombstones using remote `updated_at`/`remoteUpdatedAt` metadata for comparison.
5. Save `lastSuccessfulSyncAt` and `SyncStatus` for UI display only after the complete push/pull/merge succeeds. It never filters the next pull.

This deliberately uses a full authorized pull to reduce MVP complexity. It is suitable only for the small synthetic/pilot dataset. Full-pull pagination, incremental sync, and cursors are post-MVP optimizations.

### 7.4 Conflict policy

The single-writer rule prevents normal Owner/Captain edit conflicts. It does not make every anomaly impossible:

- Dirty local row + newer remote row (`remote.updated_at != local.remoteUpdatedAt`): retain local, mark `CONFLICT`, surface a whole-trip conflict for explicit resolution, and never silently discard either version.
- Clean local row + newer remote row: apply remote and set `CLEAN`.
- Local Submitted + remote editable: retain Submitted and investigate; never reopen implicitly.
- Remote authorization failure: stop affected entity sync, keep local data, set a safe error code, and require session/membership review.

When a conflict is detected, the assigned Captain can resolve only at **whole-trip granularity**: **Keep local** retries the local trip version only while still authorized and in a status permitting the local action; **Use server** discards local pending changes for that trip after clear confirmation. Both choices preserve a conflict/audit status until completed. Field-level merge, a rich diff editor, and automatic last-write-wins are out of scope.

### 7.5 Retry behavior

Manual sync and WorkManager share one engine and a single-run guard. WorkManager uses a network constraint, exponential backoff, and unique work so repeated taps cannot launch parallel workers. Permanent authorization/validation failures are not retried endlessly. Conflict/error metadata uses only safe `SyncErrorCode` values, never raw server payloads or tokens.

## 8. RLS access matrix

The authoritative operation-level matrix is in [MVP Contract §5](16_MVP_CONTRACT.md#5-permissions-and-domain-rules). Summary:

| Data | Owner | Captain |
|---|---|---|
| Own profile | Read/update allowed personal fields | Same |
| Business | Read own business; currency fixed | Read assigned business |
| Captain invite | Create own business invites (online) | No management; trusted registration validation only |
| Vessel | CRUD own business; delete only if unreferenced | Read active assigned-business vessels only |
| Trip | Read all own-business trips; no operational writes | Read assigned trips; create own Draft; edit own Draft/Active; delete own Draft; start/submit own |
| Catch/Expense/Sale | Read all entries of own-business trips; no writes | CRUD only on own assigned Draft/Active trips; submitted is read-only |
| Other business data | No access | No access |

RLS is tested with at least two Owners and two Captains in different businesses. UI hiding is never treated as a security control.

## 9. CSV projection

The MVP CSV includes:

- Trip ID/reference, vessel, Captain snapshot, status, departure/return, and general-area text.
- Total catch kilograms, revenue, operating costs, estimated result, and currency.
- Aggregated expense totals by category and sale totals by species.

Fields are escaped according to CSV rules, including quotes, separators, newlines, and formula-leading characters. Spreadsheet formula injection is mitigated by prefixing dangerous untrusted text. Dates are ISO-8601 and numbers use locale-independent decimal formats.
