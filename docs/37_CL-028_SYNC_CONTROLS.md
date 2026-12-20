# CL-028 — Connectivity Sync, Manual Controls, and Visible Sync Status

| Item | Value |
|---|---|
| Issue | `CL-028` — Add connectivity sync, manual controls, and visible sync status (`#22`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Implemented; JVM/WorkManager/UI tests passed on API 37 emulator; hosted Supabase sync verification pending credentials |
| Branch | `feature/CL-028-sync-worker-ui` |
| Dependencies | `CL-010`, `CL-027` |

## Delivered

### Connectivity-aware scheduling

- `workers/SyncWorker.kt` — single `CoroutineWorker` entry point delegating to `SyncRepository.syncNow()`:
  - success → `Result.success()`;
  - `NETWORK` / `UNKNOWN` → `Result.retry()` with exponential backoff;
  - `AUTH`, `FORBIDDEN`, `VALIDATION`, `CONFLICT` → `Result.failure()` (no endless deterministic retry).
- `workers/SyncScheduler.kt` — `WorkManagerSyncScheduler` enqueues one unique `OneTimeWorkRequest` per account using a SHA-256-derived work name (`catchlog-sync-<24hex>`) so account identity is not exposed in work names/logs. `ExistingWorkPolicy.KEEP` prevents duplicate work; `NetworkType.CONNECTED` constraint; `BackoffPolicy.EXPONENTIAL` at 30 seconds; shared `catchlog-sync` tag; `cancel(accountKey)` cancels that account's unique work.
- `data/sync/SyncCoordinator.kt` — combines auth session, pending-change count, and Room invalidation events:
  - schedules on authenticated app start;
  - re-enqueues (KEEP) after relevant local edits while dirty work exists;
  - cancels the previous account's work on logout and cancels old work before scheduling a new account;
  - never schedules while signed out, so queued work cannot run under a wrong/unauthenticated account.
- `DefaultAppContainer` wires `RoomSyncRepository` + `SupabaseSyncRemote` (or `UnconfiguredSyncRemote`), `DataStoreSyncStatusStore`, `AndroidConnectivityMonitor`, `WorkManagerSyncScheduler`, and starts `SyncCoordinator`.

### Manual controls and visible status

- `data/sync/ConnectivityMonitor.kt` — `AndroidConnectivityMonitor` (`NET_CAPABILITY_INTERNET`) with flow observation, plus `MutableConnectivityMonitor` for deterministic tests. Connectivity is only a hint; real network failures remain normal `SyncErrorCode.NETWORK` results.
- `ui/sync/SyncViewModel.kt` + `SyncFragment.kt` + `fragment_sync.xml` (replacing the placeholder):
  - observes live `SyncStatus` + connectivity;
  - manual **Sync now** action: checks online (offline shows a helpful message without calling the repository), calls `syncNow()` once, prevents duplicate taps while running, disables the button, shows progress;
  - renders syncing / error / conflict / pending / clean / not-synced states, pending count, last successful sync time in UTC, offline notice, and conflict trip IDs;
  - one-time completion Snackbar reports uploaded/downloaded counts plus remaining pending or conflict count; failures map to safe contract messages.
- Landing screen adds a compact live sync summary (`syncSummary`) under Sync controls: syncing/pending/conflicts/error/last synced/not synced; still navigates to the full controls screen.
- `SyncViewModel.factory` used by both landing and sync screen; no DAO/network calls from UI.

## Verification

- JVM tests:
  - `SyncCoordinatorTest`: schedules on login/local edits, cancels on logout and account switch, no work while signed out.
  - `SyncViewModelTest`: online duplicate-tap prevention, single repository call, offline no-call + event, safe error mapping, conflict summary, UTC formatting/headline mapping.
- Instrumented API 37 emulator tests:
  - `SyncWorkSchedulerTest`: deterministic hashed name, unique-work de-duplication (`KEEP`), `NetworkType.CONNECTED` constraint, tag, cancellation.
  - `SyncWorkerTest`: result mapping for success, network/unknown retry, auth/permission/validation failure.
  - `SyncScreenTest`: landing summary, pending/offline/conflict/clean states, manual online sync invocation + completion Snackbar, offline tap no-call, rotation preservation.
  - Updated `AppShellTest` sync flow for the real controls screen.
- `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` pass.

## Verification boundary

Connected hosted verification with the user's untracked `local.properties` values passed for the pull/login path: synthetic Owner Auth token request returned 200; installed debug APK showed the configured login screen (no placeholder notice), logged in as the seeded Owner, landing showed `Synced` with the server timestamp, and the Trips screen displayed the 3 seeded remote trips/vessels after WorkManager auto-sync pull. Full two-client push/conflict regression remains under CL-031. Existing unrelated Role B UI tests still have 13 pre-existing connected failures documented separately.
