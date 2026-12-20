# CL-027 — Dirty-Flag Sync Engine and Full Authorized Pull

| Item | Value |
|---|---|
| Issue | `CL-027` — Implement simple dirty-flag sync with a full business pull (`#21`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Core engine, remote adapter, merger, status store, and deterministic tests implemented; hosted Supabase integration/manual verification remains for CL-031 |
| Branch | `feature/CL-027-sync-engine` |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |

## Delivered

### Dirty-flag engine (`data/sync/RoomSyncRepository.kt`)

`SyncRepository.syncNow()` is the single shared entry point for future manual UI and WorkManager workers (`CL-028`):

- Rejects concurrent runs with a non-blocking `Mutex`; `observeSyncStatus()` reports `isRunning`, live pending count, live conflict trip ids, UI-only `lastSuccessfulSyncAt`, and safe `lastError`.
- Preconditions: authenticated session (`AuthenticationRequired`), assigned membership matching the session (`PermissionDenied`).
- At the start of a pass, resets stale `SYNCING` rows to `PENDING` and clears stale errors.
- Push order:
  1. dirty Profile edit;
  2. vessel inserts/updates;
  3. trip base upserts (new trips inserted as `DRAFT`; existing trips patch metadata only, status unchanged);
  4. entry upserts (catch, expense, sale);
  5. entry tombstones;
  6. forward trip status transitions (`DRAFT → ACTIVE → SUBMITTED`, with `submittedAt` taken from the server response);
  7. Draft trip tombstones;
  8. vessel tombstones last (after dependent trip tombstones, so the RLS `vessel_in_use` guard cannot deadlock sync).
- Eligible rows are `PENDING` or `ERROR`; `CONFLICT` rows are never pushed automatically. Eligible rows are marked `SYNCING` before remote calls; success marks `CLEAN` with the returned remote `updated_at`, failure marks `ERROR` with a safe `SyncErrorCode` and leaves other state safe.
- New offline-submitted trips follow the CL-026 staging rule: DRAFT insert → child entries → ACTIVE → SUBMITTED. Never-synced Draft tombstones insert only the trip tombstone and clear their never-created children's pending tombstones.
- Failure of any remote call aborts the push phase, resets other in-progress `SYNCING` rows to `PENDING`, preserves partial confirmed pushes as `CLEAN`, and never advances `lastSuccessfulSyncAt`.
- A completed pass runs `remote.pullAll()` once (no filter/cursor/pagination) and applies the snapshot inside one `RoomTransactionRunner` transaction. `SyncSummary.pushedCount` counts successfully acknowledged local records; `pulledCount` counts records in the full authorized snapshot; `pendingCount` and `conflictTripIds` come from live local state. Success means the pass completed, even if conflicts remain.

### Transactional merge (`data/sync/SyncSnapshotMerger.kt`)

- Full-pull snapshot is applied in order Profile → Business → vessels → trips → catches → expenses → sales inside one Room transaction; any failure rolls back all merge writes.
- Defensive scope filter: only current user's profile/business, own-business vessels/entries, and trips visible to the Owner or assigned Captain are merged.
- Clean local rows upsert idempotently from remote (including `deletedAt` tombstones); unchanged rows/timestamps are skipped so repeated pulls do not churn `localUpdatedAt`.
- Dirty local rows are never overwritten: if the remote `updated_at` differs from local `remoteUpdatedAt`, local content is preserved and the row is marked `CONFLICT` with `SyncErrorCode.CONFLICT`; same-timestamp dirty rows stay `PENDING`/other dirty state.
- Missing rows in the pull are never treated as deletions; tombstones communicate deletions.

### Remote adapter and UI-only status

- `data/sync/SupabaseSyncRemote.kt`: PostgREST implementation using stable UUID inserts/patches, expected `updated_at` filters, idempotent duplicate/zero-row verification against fetched remote rows, full unfiltered selects for pull, safe error mapping (no raw payloads/tokens logged), and explicit JsonObject payloads so nullable fields (notes/phone/deleted_at) can be cleared.
- `data/sync/SyncStatusStore.kt`: `DataStoreSyncStatusStore` persists only `lastSuccessfulSyncAt` for UI display; it is never used to filter/pull data. `InMemorySyncStatusStore` is used for deterministic tests.
- `data/sync/SyncRemote.kt`: remote boundary and `RemoteSnapshot`.
- `data/fake/FakeSyncRemote.kt`: deterministic remote with expected-timestamp conflicts, idempotent retry behavior, trip staging, tombstone cascade, failure hooks, and push-order log.

## Verification

Instrumented `RoomSyncRepositoryTest` on API 37 emulator (9 tests):

- offline workflow with profile edit, stale `SYNCING` reset, vessel upsert, new offline-submitted trip staged DRAFT → entries → ACTIVE → SUBMITTED, and idempotent second pull/sync;
- existing record updates, entry tombstone, Draft trip tombstone cascade, and vessel tombstone ordered after children/parent;
- never-synced Draft tombstone inserted alone while dirty children are cleaned without remote inserts;
- remote timestamp conflict preserves local trip+child content, marks whole trip group `CONFLICT`, reports conflict trip ids, and excludes it from automatic retry pushes;
- network push failure marks the failing row `ERROR` with safe code, reverts interrupted trip `SYNCING` to `PENDING`, preserves prior `lastSuccessfulSyncAt`, then retries idempotently with no duplicate rows;
- pull failure/RLS denial leaves local state and last-success untouched; missing session/membership preconditions return contract errors;
- merger directly verifies dirty-row preservation, conflict flagging, clean merge, scope filtering, and no inferred deletion;
- broken snapshot merge rolls back atomically (no half-applied Room writes);
- concurrent `syncNow()` is rejected while a pass is running and `SyncStatus` reflects running/pending/finished state.

`SyncErrorMappingTest` (JVM) verifies safe error-code mapping. `DataStoreSyncStatusStoreTest` verifies persisted UI-only last-success time.

Not yet verified against a hosted Supabase project with real Auth tokens because no dev credentials are configured in this environment; the PostgREST adapter compiles and follows the CL-026 RLS rules (`docs/27_CL-026_OPERATIONAL_RLS.md`), and integration evidence is tracked for `CL-031`.

## Scope boundary / follow-up

- `CL-028` wires `RoomSyncRepository` + `SupabaseSyncRemote` into the app container, WorkManager scheduling, manual sync controls, and visible sync status UI.
- `CL-029` implements whole-trip conflict resolution (`resolveTripConflict` remains a safe non-success placeholder here) and two-client connected reconciliation.
- No outbox table, incremental pull cursor, pagination, automatic field merge, or last-write-wins exists.
