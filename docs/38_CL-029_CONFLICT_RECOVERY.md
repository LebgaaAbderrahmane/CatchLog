# CL-029 — Connected Trip Lifecycle and Whole-Trip Conflict Recovery

| Item | Value |
|---|---|
| Issue | `CL-029` — Integrate connected trip lifecycle and conflict recovery (`#23`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Implemented with deterministic remote/Room and UI tests; hosted two-device Supabase verification remains for CL-031 |
| Branch | `feature/CL-028-sync-worker-ui` (batched with CL-028) |
| Dependencies | `CL-020`, `CL-027`, `CL-028` |

## Delivered

### Repository conflict resolution (`RoomSyncRepository.resolveTripConflict`)

`resolveTripConflict(tripId, resolution)` now implements whole-trip recovery for the authenticated assigned Captain:

- Preconditions: authenticated session, active Captain membership matching session, accessible nondeleted local trip assigned to self, existing trip conflict id; Owner/other role → `PermissionDenied`, inaccessible/other Captain/clean trip → `NotFound`.
- `KEEP_LOCAL`:
  - fetches the latest authorized remote snapshot (`pullAll`) first; network/RLS failures leave local conflict data untouched;
  - verifies remote trip is still assigned to this Captain (`PermissionDenied` if revoked) and server trip is not `SUBMITTED` (`InvalidTripState`) / server tombstone does not conflict with live local trip (`Conflict`);
  - refreshes every conflicting trip-group row's expected base `remoteUpdatedAt` from the latest remote row, preserves local content, sets `PENDING`/clears `lastSyncError`, and adopts a forward-only server `ACTIVE` status when local was still `DRAFT` so the retry can advance validly;
  - the next sync retries the local intent with the updated expected timestamp.
- `USE_SERVER`:
  - requires the same authorized Captain scope; pulls the full authorized snapshot first and verifies the remote trip belongs to this Captain/business (`PermissionDenied`/`NotFound` otherwise);
  - inside one Room transaction removes only the selected trip and its local children (including local-only pending rows) and restores the remote trip + children as `CLEAN` with remote timestamps; other trips/business data are untouched;
  - pull failure leaves the conflict intact.
- Server lifecycle invariants remain enforced by CL-026 triggers/RLS (`DRAFT → ACTIVE → SUBMITTED`, server `submittedAt`, submitted freeze, tombstones), including idempotent no-op retries; the sync engine stages offline-created trips through DRAFT/entries/status as required.

### Conflict recovery UI

- `TripDetailViewModel` observes `SyncRepository.observeSyncStatus()` conflict ids alongside trip/vessel/summary/membership.
- Trip detail shows a conflict section for a conflicted trip:
  - explains the local edit UTC time and saved server base version (or “not synced yet”) and that only this trip is affected;
  - assigned Captain sees **Keep local changes** and **Use server version**; Owner/other roles see read-only notice and cannot invoke recovery;
  - `KEEP_LOCAL` is disabled locally for already-`SUBMITTED` trips; server-submitted/revoked/network failures map to clear safe messages while preserving the conflict;
  - `USE_SERVER` always requires the reusable `ConfirmationDialog` with explicit discard warning; Cancel performs no call;
  - success Snackbar/event identifies the chosen resolution; conflict section disappears reactively once conflict ids clear.
- Conflict timestamps/explanation and actions are accessible (`accessibilityLiveRegion`, 48dp buttons, progress description).

## Verification

- Instrumented `RoomSyncRepositoryTest` additions (4 new tests): Keep-local base timestamp refresh + successful retry; Use-server replaces only selected trip/children and removes local-only pending child while preserving another trip; server-submitted blocks Keep-local but allows Use-server; revoked Captain rejects both; Owner/other-Captain/clean-trip/pull-failure behavior.
- JVM `TripConflictRecoveryViewModelTest`: Keep-local/Use-server events, safe blocked/error messages, Owner and local-Submitted UI capability restrictions.
- Instrumented `TripConflictUiTest`: conflict explanation visible, Use-server confirmation Cancel/Confirm flow, Keep-local direct resolution, Snackbars and conflict-section clearing.
- Combined run of `RoomSyncRepositoryTest`, `TripConflictUiTest`, `SyncScreenTest`, worker scheduler/worker tests: all passed on API 37 emulator.
- Hosted two-device sequential conflict evidence against the configured Supabase project remains part of CL-031.

## Scope boundary

Field-level merge, automatic last-write-wins, reopening submitted trips, Owner override, multi-device simultaneous editing, and realtime locking remain out of MVP scope.
