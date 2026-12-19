# Roles and Collaboration Contracts

The team has two students. **Every story/task has exactly one accountable owner; there are no shared issues.** Epics are unowned umbrella summaries that group related child issues.

| Member | Role | Owned child issues |
|---|---|---|
| **LebgaaAbderrahmane** | **Role A — Offline Data, Domain, Sync and Release Verification** | **12** |
| **Moumennjr** | **Role B — Android Workflows, Identity, Entries and Reporting** | **14** |

Workload is balanced by estimated effort rather than issue count: Role A has fewer, deeper tasks; Role B has more vertical Android workflows. The `shared` ownership label is retired. The other member reviews pull requests and reports bugs, but does not own the issue.

## Issue ownership

### Role A — `LebgaaAbderrahmane`

- `CL-008` Room database and repository foundation
- `CL-014` Account deletion through a secured Edge Function
- `CL-015` Offline vessel data and domain operations
- `CL-017` Offline trip repository and lifecycle model
- `CL-020` Trip activation, submission, and single-writer guards
- `CL-024` Trip financial estimate
- `CL-026` Business isolation and trip permissions with RLS
- `CL-027` Dirty-flag sync with full authorized pull
- `CL-028` Connectivity sync, manual controls, and visible sync status
- `CL-029` Connected trip lifecycle and conflict recovery
- `CL-031` End-to-end MVP, offline, and security regression
- `CL-032` Demo rehearsal and release-hardening handover

### Role B — `Moumennjr`

- `CL-007` Android bootstrap and quality checks
- `CL-009` Supabase development environment and cloud schema
- `CL-010` XML app shell and reusable form patterns
- `CL-011` Signup, login, logout, and session restoration
- `CL-012` Owner business and Captain invitation
- `CL-013` Profile details and password change
- `CL-016` Vessel XML CRUD screens
- `CL-018` Fishing trip XML CRUD screens
- `CL-019` Trip search, filtering, and deterministic sorting
- `CL-021` Offline catch-entry workflow
- `CL-022` Offline expense-entry workflow
- `CL-023` Offline sale-entry workflow
- `CL-025` Complete trip CSV export
- `CL-030` Validated forms, accessibility, and UI state polish

All 26 child issues (`CL-007`–`CL-032`) have exactly one owner. Six epics (`CL-001`–`CL-006`) are unowned summaries.

## Areas of responsibility

| Area | Role A | Role B |
|---|---|---|
| Core ownership | Room entities/DAOs/migrations, repository contracts, atomic persistence, pure domain rules, financial calculations, sync engine/WorkManager, RLS policies, conflict recovery, regression coordination | Android XML/ViewBinding shell, navigation, validated forms, authentication/session, business invite/join UX, vessel/trip/entry screens, CSV export, accessibility, Supabase project/Auth setup and initial cloud schema |
| Cloud ownership | RLS policies and server-side lifecycle/conflict behavior; `delete-account` Edge Function and data cleanup; `SyncRepository` full-pull/merge integration | Development Supabase project setup, Auth configuration, initial migrations matching the contract, client Auth/Postgrest wiring for UI flows, CSV document export |
| Quality ownership | Pure JVM domain/finance/state tests, Room migration/DAO/transaction tests, sync conflict/idempotence tests, RLS cross-business evidence, final regression owner | Auth/membership workflow tests, form validation/rotation tests, role-aware UI tests, CSV golden/escaping tests, accessibility checks, bug reports with reproduction evidence |

Role A must not become “only database setup”: Role A owns security, account-deletion backend, sync behavior, and release verification. Role B is not “only screens”: Role B owns the Supabase environment/schema baseline, authentication/membership, entry vertical slices, and reporting.

## Modules and directory stewardship

| Path/module | Primary steward | Rule |
|---|---|---|
| `app/.../data/local/`, `data/repository/` | Role A | Room entities/DAOs stay behind repository interfaces consumed by ViewModels. |
| `app/.../domain/` | Role A | Pure trip rules, validation, money/gram calculations, and error/result contracts; no Android/Room/Supabase imports. |
| `app/.../data/remote/`, `data/sync/` | Role A | No network calls in Activities/Fragments; Role B agrees Auth/session/error boundaries. |
| `app/.../data/auth/` (Supabase Auth adapter) | Role B | Uses shared domain error/result types; no tokens/passwords in logs. |
| `app/.../ui/auth/`, `ui/business/`, `ui/profile/` | Role B | Role A provides cached membership/account cleanup support through repositories. |
| `app/.../ui/vessels/`, `ui/trips/` | Role B | Consume `VesselRepository`/`TripRepository`; never DAOs or Supabase directly. |
| `app/.../ui/entries/`, catch/expense/sale workflows | Role B | Role B owns entry vertical slices and ViewModels over `TripEntryRepository`; Role A reviews persistence/atomicity. |
| `app/.../ui/reports/` | Role B | Uses `ReportRepository` snapshot/summary from the canonical contract. |
| `app/.../workers/` | Role A | Scheduling, account handoff, and idempotent sync. `CL-028` is owned by Role A and includes the minimal manual/status UI integration; Role B reviews the UX. |
| `app/src/main/res/layout/`, `navigation/`, `values/` | Role B | Shared screens use consistent strings, validation, loading/error, and accessibility patterns. |
| `supabase/migrations/` | Role B for `CL-009` baseline; Role A for `CL-026` RLS/lifecycle migrations | Apply forward migrations; never edit an already-shared migration silently; coordinate timestamp/order before pushing. |
| `supabase/functions/delete-account/` | Role A | Role A implements the function, invocation hook, and local cleanup; Role B reviews Auth/UI behavior. Service key exists only in function secrets. |
| `app/src/test/`, `app/src/androidTest/` | Both | Each owner tests their issues; reviewer checks high-risk evidence and reproduces key flows. |

## Collaboration rules

1. **One owner per issue.** Do not co-assign child issues. The non-owner reviews PRs, reviews contracts, reproduces high-risk flows, and reports defects.
2. **Contract first.** Field names, permissions, repository signatures, and error/result types come only from `docs/16_MVP_CONTRACT.md`. Changes require a contract PR/comment agreed by both before implementation.
3. **No waiting on complete implementations.** Work against the frozen contract and deterministic fakes. If a blocking dependency is not complete, record an interface-first exception with the contract/stub and proceed on the independent layer.
4. **PR review is not shared ownership.** The owner remains accountable for fixing review findings and closing the issue. Aim for review within one working day.
5. **Bugs in another module:** create/comment a focused bug with reproduction evidence and assign/tag that module’s owner; do not silently take over their issue.
6. **No cross-account/data shortcuts.** Never weaken RLS, hide authorization failures, or ship service-role keys to make a demo pass.
7. **Integration cadence:** integrate small PRs at least twice a week; do not accumulate week-long unmerged work.
8. **Shared files:** coordinate before editing the same layout/migration/shared string resource. An owner can make necessary cross-module changes for their issue after notifying the steward; request review from the steward.

## Technologies to learn

### Role A

- Kotlin coroutines/Flow; Room entities, relations, indices, transactions, migrations, and instrumented tests.
- SQLite query design for search/filter/sort and aggregate financial reads.
- Repository/use-case boundaries and deterministic trip state machines.
- Supabase PostgREST Kotlin access, stable UUID upserts, remote timestamp checks, `syncState`/`lastSyncError`, full authorized pulls, idempotent merges, and tombstones.
- PostgreSQL RLS, membership helper functions, `SECURITY DEFINER` RPC risks, and multi-business fixtures.
- WorkManager scheduling/backoff/unique work, conflict recovery, and release regression.
- Edge Function JWT verification, server-only secrets, and account-deletion cleanup; integer minor units/grams.

### Role B

- Native Kotlin, XML Views, ViewBinding, Fragments, Navigation, RecyclerView, ViewModel/SavedState, and Material forms.
- Supabase project setup, Auth configuration, session persistence/refresh, signup/login/logout, profile/password, secure invite/join flows, and Edge Function invocation from the client.
- Supabase SQL schema baseline and Auth/PostgREST client boundaries; coordination with Role A’s RLS/contract.
- Room/repository integration for own Draft/Active entry workflows, validation/error mapping, loading/empty/offline states, accessibility/TalkBack, and UI tests.
- Manual sync controls/status presentation consuming `SyncRepository`, whole-trip conflict UI, CSV escaping, and Storage Access Framework `ACTION_CREATE_DOCUMENT`.

### Both

- Supabase SQL/RLS verification with two businesses and both roles.
- Coroutine test dispatchers, deterministic fakes, Android instrumented tests, and end-to-end offline/online evidence.
- Threat awareness: no secrets in source/APK, least privilege, safe logs, server-side authorization, and production email-confirmation hardening.
- Final demo participation: each member presents their owned issues and answers cross-cutting questions.

## Testing duties

- The issue owner writes the tests required by the issue, not in a later cleanup pass.
- The non-owner reviews at least one high-risk test or manual scenario for security/sync/CSV/deletion changes and records evidence.
- Role A maintains pure JVM tests for state/finance/validation/error contracts, sync decision tests, Room transaction/DAO tests, and RLS matrix evidence.
- Role B maintains XML navigation/form tests, session/membership flows, entry CRUD UI, role-aware actions, rotation/state restoration, accessibility checks, CSV golden tests, and reproduces UI bugs.
- Role A owns the `CL-031` regression matrix and coordinates `CL-032`; Role B provides evidence/fixes for its modules. Both must sign off on the final demo.
- A UI-only denial is never accepted as proof of authorization; direct PostgREST/SQL denial evidence is required.

## Shared contracts (no co-owned issues)

1. **Identity:** UUID strings generated locally; `businessId` scoping; no auto-increment identity.
2. **Metadata:** follow [`docs/16_MVP_CONTRACT.md`](../16_MVP_CONTRACT.md) — `createdAt`, `localUpdatedAt`, `remoteUpdatedAt`, `syncState`, optional safe `lastSyncError`, operational `deletedAt`. Each business write and `syncState` update is one Room transaction. No separate outbox.
3. **Money and weight:** `Long` minor units in one fixed two-decimal business currency; `Long` grams; calculations in pure Kotlin; no `Double` money.
4. **Trip state:** `DRAFT -> ACTIVE -> SUBMITTED`. Only the assigned Captain edits Draft/Active trips and entries; Owners are read-only operational; Submitted is immutable; Draft deletion tombstones children.
5. **Data flow:** UI observes domain state through ViewModels/repositories. Expected failures use `AppResult`/`AppError`; no SQL/PostgREST in UI; cancellation is rethrown.
6. **Membership:** business ID/role come from authenticated session/membership, never screen arguments; registration/invite/delete-account use least-privilege server functions.
7. **Sync:** push eligible dirty Profile/vessel/trip/child/tombstone records by stable UUID in dependency order, then full-pull the authorized small dataset; clean merge idempotent, dirty rows preserved, conflicts whole-trip only; `lastSuccessfulSyncAt` UI-only. No cursors, pagination, realtime, or multi-writer merge.
8. **Changes:** the owner proposes any schema/repository/navigation/error contract change in an issue/PR comment before implementation and updates affected tests/stubs/fakes in the same change.
9. **Review timing:** reviewer responds with approval or specific requested changes within one working day; owner merges after approval and passing checks.
10. **Scope:** simplest behavior satisfying contract/acceptance criteria; new ideas go to parking lot, not MVP.

## Collaboration boundaries

- Role A should not silently edit Role B-owned screens to fix UI; report the issue or coordinate a minimal cross-module change.
- Role B should not silently alter Room schema, repository signatures, or RLS policies; propose a contract change to Role A and agree before coding.
- Shared resource names/layout files and migration timestamps must be coordinated in the issue/PR before editing.
- If a required interface is not ready, both agree on the fake/stub signature from the contract and continue independently.
