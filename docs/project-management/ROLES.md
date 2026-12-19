# Roles and Collaboration Contracts

The team has two students and no personal pre-assignment. **Role A** and **Role B** are substantial, interchangeable responsibility areas. Workload is balanced by effort and complexity, not by counting files or screens: Role A has fewer but deeper database/domain/synchronization issues, while Role B has more vertical Android workflows. Both contribute to shared cloud security and integration issues.

## Responsibility matrix

| Area | Role A — Offline Data, Domain and Sync | Role B — Identity, Android Workflows and Reporting |
|---|---|---|
| Primary lead issues | `CL-008`, `CL-015`, `CL-017`, `CL-020`, `CL-024`, `CL-027`, `CL-028` | `CL-010`, `CL-011`, `CL-012`, `CL-013`, `CL-016`, `CL-018`, `CL-019`, `CL-025`, `CL-030` |
| Shared/co-led issues | `CL-007`, `CL-009`, `CL-014`, `CL-021`–`CL-023`, `CL-026`, `CL-029`, `CL-031`, `CL-032` | Same shared set; each weekly plan names the lead per deliverable. |
| Core accountability | Room schema, DAOs, atomic business-write/dirty-flag transactions, repositories, platform-independent domain rules, local queries, money/gram calculations, full-pull sync engine and workers, conflict safety | Auth and membership UX, XML/ViewBinding screens, navigation, validated forms, lifecycle actions, sync controls/status, CSV export, account-deletion function, accessibility |
| Cloud accountability | Postgrest data access, schema alignment, RLS policy design/tests, remote timestamps, full authorized dataset reads | Supabase Auth/session, invite/join RPC UX, profile/password flows, Edge Function invocation and deletion UX |
| Quality accountability | Repository/domain/sync unit tests, migration tests, isolation and conflict integration tests | UI/instrumentation tests, form/state restoration tests, report golden files, role-based workflow tests |

Role A must not become “only database setup,” and Role B must not become “only easy screens.” Role A owns the most technically risky offline/sync rules; Role B owns complete identity, membership, reporting, and all Android interaction quality. Both implement and debug vertical slices in shared entry/finance issues.

## Modules and directories

Paths below are logical targets under the Android package and repository; adapt the package name without creating parallel architectures.

| Path/module | Primary steward | Collaboration rule |
|---|---|---|
| `app/.../data/local/`, `data/repository/` | Role A | Entities/DAOs stay behind repository interfaces consumed by ViewModels. |
| `app/.../domain/model/`, `domain/usecase/` | Role A | Pure lifecycle, validation, writer, and financial rules have JVM tests. |
| `app/.../data/remote/`, `data/sync/` | Role A | Role B agrees auth/session and error contracts; no network calls in Activities/Fragments. |
| `app/.../ui/auth/`, `ui/business/`, `ui/profile/` | Role B | Role A supplies cached business/membership state and deletion cleanup. |
| `app/.../ui/vessels/`, `ui/trips/`, `ui/entries/` | Role B | ViewModels use repositories/use cases, never DAOs or Supabase directly. |
| `app/.../ui/reports/` | Role B | Role A supplies stable report rows and financial totals. |
| `app/.../workers/` | Role A with Role B | Role A owns scheduling, account handoff, and idempotent sync work; Role B owns manual controls/status UX. |
| `app/src/main/res/layout/`, `navigation/`, `values/` | Role B | Shared screens use the same strings, validation, loading/error, and accessibility patterns. |
| `supabase/migrations/` and RLS test SQL | Shared, Role A data lead | Apply forward migrations in the development project; never weaken RLS to make a test pass. |
| `supabase/functions/delete-account/` | Role B, with shared security review | Role B implements the function and invocation; Role A verifies relational/local cleanup. Service key exists only in function secrets; app uses the caller JWT. |
| `app/src/test/`, `app/src/androidTest/` | Both | Each role tests its lead area and reviews the other role’s integration contract. |

## Technologies to learn

### Role A

- Kotlin coroutines and `Flow`; Room entities, relations, indices, transactions, migrations, and instrumentation tests.
- SQLite query design for search/filter/sort and aggregate financial reads.
- Repository/use-case boundaries and deterministic trip state machines.
- Supabase Postgrest Kotlin access patterns, stable UUID upserts, remote timestamp checks, dirty flags, full business/own-Captain-scope pulls, idempotent merges, and tombstones.
- PostgreSQL row-level security, membership helper functions, `SECURITY DEFINER` RPC risks, and multi-business test fixtures.
- WorkManager constraints, unique work, account handoff, backoff, execution semantics, offline retry, conflict detection, and safe local/remote reconciliation.
- Money as integer minor units, weight as integer grams, and CSV-ready deterministic financial rows.

### Role B

- Native Android Kotlin, XML Views, ViewBinding, Fragments, Navigation, RecyclerView, ViewModel/SavedState, and Material form controls.
- Supabase Auth session persistence/refresh, signup/login/logout, profile and password change behavior.
- Secure invite/join and delete-account flows, including Edge Function invocation with a user access token.
- XML validation, inline errors, keyboard behavior, accessibility/TalkBack, loading/empty/error/offline states, and UI tests.
- Manual sync interactions, observable WorkManager/repository status, offline/conflict explanations, and Worker/UI integration tests with Role A.
- Storage Access Framework `ACTION_CREATE_DOCUMENT`, content URIs, CSV escaping, and instrumentation/golden-file tests.

### Both

- Supabase SQL/RLS tests with at least two businesses and both app roles.
- Coroutine test dispatchers, fakes, Android instrumented tests, and end-to-end offline/online test data.
- Threat awareness: no secrets in source/APK, least privilege, safe logs, server-side authorization, and production email confirmation.

## Deliverables by role

**Role A delivers:** versioned local schema and migrations; repository/domain contracts; vessel and trip behavior; financial calculations; sync engine; conflict-safe persistence; RLS/data integration tests; fixtures for offline and conflicting records.

**Role B delivers:** app/navigation/form foundation; authentication and session screens; business create/invite/join; profile/password and deletion interaction; vessel/trip/entry screens; search/filter/sort UX; sync controls/status; CSV export; accessible UI tests; demo flow.

**Jointly deliver:** cloud schema and RLS, account deletion function, catch/expense/sale vertical slices, connected lifecycle enforcement, full regression suite, seeded demo, and release/hardening checklist.

## Testing duties

- The implementing role writes tests with the issue, not in a later cleanup pass.
- The other role reviews at least one high-risk test per shared L issue: sync conflicts, RLS cross-business denial, trip locking, deletion, or CSV correctness.
- Role A maintains pure JVM tests for money/lifecycle/sync decisions and Room migration/DAO tests.
- Role B maintains critical XML navigation/form tests and verifies role-aware action visibility plus state restoration.
- Both run the M4 end-to-end matrix on a real device or emulator with network toggling and two isolated business fixtures.
- A UI-only denial is never accepted as proof of authorization; direct Postgrest/SQL denial is required.

## Shared contracts

1. **Identity:** every syncable record has a client-generated UUID and `businessId`; server/local mapping never relies on auto-increment IDs.
2. **Metadata:** every synchronized Room record follows [`docs/16_MVP_CONTRACT.md`](../16_MVP_CONTRACT.md): UUID ID, UTC `createdAt`/`localUpdatedAt`/`remoteUpdatedAt`, `syncState`, optional safe `lastSyncError`, and operational nullable `deletedAt` tombstones. Each business write and `syncState` update is one Room transaction. Tombstoned rows do not appear in normal queries or totals. No separate outbox table is used.
3. **Money and weight:** store amounts as integer minor units plus one business currency and weights as integer grams. Financial calculations stay in platform-independent domain code and never use `Double`.
4. **Trip state:** `DRAFT -> ACTIVE -> SUBMITTED`. Only the assigned Captain creates/edits draft or active trips and their children; Owners have read-only operational access; submitted trips are immutable. Deletes are assigned-Captain, draft-only.
5. **Data flow:** UI observes domain models through ViewModels/repositories. Suspend operations return a common result/error contract; UI does not know SQL or Postgrest details.
6. **Membership:** business IDs come from authenticated membership state, never from an arbitrary screen argument alone. Join and delete-account operations are server functions with least-privilege grants.
7. **Sync:** push all dirty vessels/trips/children/tombstones in dependency order with stable UUID upserts, then full-pull the current Owner business or own-Captain visible scope. Merge clean remote rows idempotently and preserve/flag dirty rows. Last successful sync is UI-only, not a cursor. Unique WorkManager and manual entry points call the same engine; retries create no duplicates. No incremental cursors, pagination, cursor-overlap protocol, or separate outbox belongs in the MVP; those are post-MVP optimizations. Conflicts remain visible and recoverable.
8. **Changes:** the role changing a schema, repository signature, navigation argument, or error contract posts the proposed change before implementation and updates affected tests/stubs in the same issue.
9. **Review/integration:** cross-role interfaces are reviewed by the non-lead role. Integrate at least midweek and before each milestone gate; do not accumulate week-long unmerged vertical slices.
10. **Architecture boundaries:** UI contains no SQL, Postgrest calls, sync loops, or financial calculations. Domain code has no Android, Room, or Supabase imports. Repositories mediate all local/remote writes and their transactional dirty metadata. Field names, repository signatures, permissions, and result/error types come only from `docs/16_MVP_CONTRACT.md`.
11. **Scope:** questions default to the simplest behavior that satisfies acceptance criteria. New ideas go to a parking lot, not into the four-week backlog.
