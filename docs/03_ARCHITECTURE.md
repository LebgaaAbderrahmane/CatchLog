# System Architecture

## 1. Architecture overview

CatchLog uses a single Android application, a local Room database, and a managed Supabase backend. The local database is the application's read source during normal use. Remote synchronization is an integration concern, not something activities call directly.

```mermaid
flowchart LR
    subgraph Android[Android application]
        UI[XML Activities / Fragments / RecyclerView]
        VM[ViewModels and UI state]
        UC[Domain rules and calculations]
        REPO[Repositories]
        ROOM[(Room / SQLite)]
        AUTH[Supabase Auth adapter]
        SYNC[Sync engine and WorkManager]
        CSV[CSV exporter]
        UI --> VM --> UC --> REPO
        REPO --> ROOM
        REPO --> AUTH
        SYNC --> REPO
        SYNC --> ROOM
        VM --> CSV
    end

    subgraph Cloud[Supabase]
        SA[Auth]
        DB[(Postgres + PostgREST)]
        RLS[Row Level Security]
        FN[delete-account Edge Function]
    end

    AUTH --> SA
    SYNC --> DB
    DB --> RLS
    AUTH --> FN
    FN --> SA
```

## 2. Component responsibilities

### UI layer

Activities, fragments, XML layouts, adapters, dialogs, and form error rendering. The UI:

- Displays immutable UI state.
- Sends user intents to ViewModels.
- Does not execute SQL, PostgREST queries, financial calculations, or sync loops.
- Handles lifecycle-aware collection and explicit/implicit Android intents.

### ViewModel layer

- Holds screen state across configuration changes.
- Validates UI input with domain validators.
- Launches suspend operations and exposes loading/content/error states.
- Converts domain failures into safe user-facing messages.

### Domain layer

Plain Kotlin models and rules for:

- Trip state transitions.
- Submission checks.
- Entry validation.
- Revenue, cost, and result calculations.
- Search/filter/sort parameters.
- Sync invariants that must not depend on Android UI.

This layer has no Android, Room, Ktor, or Supabase imports.

### Repositories

Repositories coordinate local and remote data according to the canonical interfaces in [MVP Contract §6](16_MVP_CONTRACT.md#6-repository-contracts):

- `AuthRepository` — Supabase session, registration/login/logout, profile, password, and account deletion.
- `BusinessRepository` — current business cache and Owner-only Captain invite creation.
- `VesselRepository` — business-scoped active vessel reads and Owner writes.
- `TripRepository` — trip queries, metadata edits, start/submit commands, and Draft deletion.
- `TripEntryRepository` — catch, expense, and sale CRUD through the parent trip.
- `ReportRepository` — financial summary and read-only report snapshot for CSV.
- `SyncRepository` — dirty-record status, push/full-pull, and whole-trip conflict resolution.

The UI observes local data. Repositories derive the current user/business/role from the session and cached membership; they do not bypass RLS or trust role, business, captain, status, ID, or sync metadata supplied by an input field.

### Local data layer

Room entities, DAOs, relationships, migrations, type converters, and sync metadata. Every remote-synchronized record has a UUID and timestamps. Deletions use tombstones so they can propagate.

### Remote data layer

Supabase Auth, PostgREST DTOs/mappers, and Edge Function calls. DTOs remain separate from Room/domain models so remote serialization changes do not leak across the app.

### Synchronization

A manual sync action and a WorkManager worker invoke the same sync engine. The worker uses a network constraint and exponential backoff. There is no realtime WebSocket dependency in the MVP.

## 3. Main data flows

### Offline write

1. The user submits a valid form.
2. The ViewModel invokes a domain/repository action.
3. A Room transaction writes the record/tombstone and its pending sync metadata.
4. The UI immediately observes the new local state.
5. Sync is scheduled; no network success is required for the local confirmation.

### Push/pull synchronization

1. Verify an authenticated online session.
2. Push pending vessels in dependency order.
3. Push trips, then catches/expenses/sales and tombstones.
4. Record per-entity failures without deleting pending work.
5. Pull the full remote dataset visible to the current business/Owner or own-Captain scope, which is intentionally limited to small MVP datasets.
6. Apply remote changes idempotently only when they do not overwrite dirty local records.
7. Save the last-success time for display and expose a sync summary. Incremental cursors and pagination are post-MVP concerns.

Detailed ordering and conflict rules are in [Data and Synchronization](04_DATA_AND_SYNC.md).

### Trip financial report

The repository reads non-deleted entries from Room. A pure domain calculator sums sale minor units and expense minor units. The UI formats the result for the business currency; it does not recalculate it.

## 4. Trip ownership model

The MVP deliberately uses a **single-writer model**:

- The assigned Captain edits their Draft/Active trip and its entries.
- An Owner reads trips in the same business but cannot edit them.
- Submission makes the trip read-only.
- A Captain using two devices to edit the same trip concurrently is unsupported and is not presented as reliable.

This is not a general collaborative conflict solver. It is a scoped product rule that makes four-week offline synchronization testable.

## 5. Navigation

- A launcher/session route chooses authentication or the authenticated main flow.
- Authentication contains registration, login, and Captain invitation entry.
- The authenticated flow contains Home, Trips, Vessels, and Profile.
- Explicit intents open trip editing/details where this clarifies the course's Intent/Bundle concepts.
- An implicit `ACTION_CREATE_DOCUMENT` intent exports CSV to a user-selected URI and handles cancellation or unavailable document providers gracefully.
- Back navigation preserves unsaved form state and confirms destructive cancellation where necessary.

The initial Gradle skeleton contains only a placeholder `MainActivity`; this navigation is implemented through backlog issues.

## 6. Error model

Expected failures use the canonical `AppResult<T>` and `AppError` definitions in [MVP Contract §7](16_MVP_CONTRACT.md#7-result-and-error-contract): validation, invalid credentials, authentication required, permission denied, not found, vessel in use, network required, invalid trip state, conflict, sync, and unexpected errors. UI messages are mapped from safe codes to resources and do not expose SQL, access tokens, stack traces, or backend payloads. Unexpected errors are logged with non-sensitive context; cancellation is rethrown.

## 7. Configuration and secrets

- The Android build reads `supabase.url` and `supabase.publishableKey` from untracked `local.properties` or environment variables.
- Empty values are allowed for the placeholder build but disable real backend initialization.
- The Supabase publishable/anon key is not a privileged secret, but RLS is mandatory.
- The service-role key exists only in server-side function secrets and is never downloaded to Android.

## 8. Maintainability and scaling considerations

The MVP is intentionally one Gradle app module. Domain/data/UI packages provide boundaries without the overhead of a multi-module build. New entities require local schema, remote policy, mapper, and sync-order updates. Pagination or incremental trip queries can be added when real data volume justifies them. A future general collaborative model would require a separate design review rather than a small patch.

## 9. Key architectural decisions

| Decision | Reason | Trade-off |
|---|---|---|
| Native Kotlin + XML | Direct course alignment and straightforward Android Studio support | No shared cross-platform UI |
| Room as local source | Reliable offline behavior and observable queries | Schema/mapping work is required |
| Supabase managed backend | Auth, Postgres, RLS, and PostgREST reduce custom server work | Platform concepts and hosted configuration must be learned |
| Single-writer trips | Predictable MVP sync | Not suitable for simultaneous collaboration |
| WorkManager | Appropriate for deferrable network sync with constraints | Execution is not immediate or exact |
| CSV before PDF | Simple, testable export with little scope | Less polished than a designed PDF report |
| One app module | Faster four-week setup | Package discipline is necessary |
