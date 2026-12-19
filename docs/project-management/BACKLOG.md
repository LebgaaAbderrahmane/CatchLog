# CatchLog MVP Backlog Index

**Total: 32 issues — 6 epics and 26 stories/tasks.** Every planned issue is MVP scope; there is no post-MVP implementation epic. Dependencies identify blockers and form an acyclic sequence. Roles indicate accountability, not personal names or GitHub assignees.

## Epic index

| ID | Epic | Role | Completion milestone | Dependencies | Scope/outcome |
|---|---|---|---|---|---|
| [CL-001](issues/CL-001.md) | Foundation and shared architecture | Shared | M1 Foundation | — | Buildable Android/Room/Supabase baseline and shared contracts. |
| [CL-002](issues/CL-002.md) | Identity, business membership, and account lifecycle | Shared | M3 Connected MVP | CL-001 | Complete Auth, business invite/join, profile/password, and secure deletion. |
| [CL-003](issues/CL-003.md) | Offline vessels and fishing trips | Shared | M2 Offline Core | CL-001, CL-002 | Offline vessel/trip CRUD, discovery, lifecycle, and writer rules. |
| [CL-004](issues/CL-004.md) | Catch, expense, sale, and trip finances | Shared | M3 Connected MVP | CL-003 | Offline financial entries, estimate/summary, and CSV report. |
| [CL-005](issues/CL-005.md) | Synchronization, authorization, and data security | Shared | M3 Connected MVP | CL-001, CL-002, CL-003, CL-004 | RLS isolation, reliable sync, WorkManager, and conflict recovery. |
| [CL-006](issues/CL-006.md) | UI quality, validation, and demonstration | Shared | M4 Validation | CL-002, CL-003, CL-004, CL-005 | Accessible validated UI, full regression, demo, and hardening handoff. |

Child issues retain the authoritative dependencies; every listed dependency must be Done before the dependent issue is Ready.

## CL-001 — Foundation and shared architecture

| ID | Type | Title | Role | Milestone | Dependencies | Scope |
|---|---|---|---|---|---|---|
| [CL-007](issues/CL-007.md) | Task | Bootstrap the Android app and quality checks | Shared | M1 | — | Single-module Kotlin/XML/ViewBinding app, dependencies, config, and baseline tests. |
| [CL-008](issues/CL-008.md) | Task | Create the Room database and repository foundation | Role A | M1 | CL-007 | All local entities/DAOs, UUID/dirty/error metadata, atomic writes, repositories, migrations, and fakes. |
| [CL-009](issues/CL-009.md) | Task | Create the Supabase development environment and cloud schema | Shared | M1 | CL-007, CL-008 | Ordered cloud schema, RLS-enabled baseline, public Auth config, and local/remote mapping. |
| [CL-010](issues/CL-010.md) | Story | Build the XML app shell and reusable form patterns | Role B | M1 | CL-007 | Navigation, role landing placeholders, validation, UI states, and accessibility conventions. |

## CL-002 — Identity, business membership, and account lifecycle

| ID | Type | Title | Role | Milestone | Dependencies | Scope |
|---|---|---|---|---|---|---|
| [CL-011](issues/CL-011.md) | Story | Implement signup, login, logout, and session restoration | Role B | M1 | CL-009, CL-010 | Validated Auth screens, token/session lifecycle, safe logout, and pending-change warning. |
| [CL-012](issues/CL-012.md) | Story | Create an Owner business and join a Captain by invite code | Role B | M2 | CL-008, CL-011 | Transactional one-business membership, Owner invite, Captain join RPC, and local cache. |
| [CL-013](issues/CL-013.md) | Story | Edit profile details and change account password | Role B | M3 | CL-010, CL-011 | Current-user profile edit, password validation/change, and cache consistency. |
| [CL-014](issues/CL-014.md) | Story | Delete an account through a secured Supabase Edge Function | Shared | M3 | CL-011, CL-012 | JWT-verified role-specific deletion, server-only service key, warnings, and local cleanup. |

## CL-003 — Offline vessels and fishing trips

| ID | Type | Title | Role | Milestone | Dependencies | Scope |
|---|---|---|---|---|---|---|
| [CL-015](issues/CL-015.md) | Story | Implement offline vessel data and domain operations | Role A | M2 | CL-008, CL-012 | Business-scoped vessel CRUD, uniqueness, referenced-delete guard, and tombstones. |
| [CL-016](issues/CL-016.md) | Story | Build vessel XML CRUD screens | Role B | M2 | CL-010, CL-015 | Offline vessel list/editor/detail/delete with validation and accessible states. |
| [CL-017](issues/CL-017.md) | Story | Implement the offline trip repository and lifecycle model | Role A | M2 | CL-008, CL-012, CL-015 | Captain draft CRUD, platform-independent status rules, vessel references, and Owner reads. |
| [CL-018](issues/CL-018.md) | Story | Build fishing trip XML CRUD screens | Role B | M2 | CL-010, CL-017 | Captain offline trip editor/detail/delete and role/state-aware Owner read views. |
| [CL-019](issues/CL-019.md) | Story | Add trip search, filtering, and deterministic sorting | Role B | M2 | CL-018 | Room-backed text search, status/date filters, reset, and stable sorting. |
| [CL-020](issues/CL-020.md) | Story | Enforce trip activation, submission, and single-writer guards | Role A | M2 | CL-017, CL-018 | Captain-only editable-trip rules, Owner reads, idempotent submission, and immutable lock. |

## CL-004 — Catch, expense, sale, and trip finances

| ID | Type | Title | Role | Milestone | Dependencies | Scope |
|---|---|---|---|---|---|---|
| [CL-021](issues/CL-021.md) | Story | Implement the offline catch-entry workflow | Shared | M2 | CL-018, CL-020 | Catch CRUD, integer-gram/count validation, XML editor, parent permissions, and tombstones. |
| [CL-022](issues/CL-022.md) | Story | Implement the offline expense-entry workflow | Shared | M2 | CL-018, CL-020 | Exact-money expense CRUD, category/date form, currency, and trip rules. |
| [CL-023](issues/CL-023.md) | Story | Implement the offline sale-entry workflow | Shared | M2 | CL-018, CL-020 | Independent sale CRUD, exact totals, integer-gram weight/buyer fields, and trip rules. |
| [CL-024](issues/CL-024.md) | Story | Calculate and display the trip financial estimate | Role A | M2 | CL-021, CL-022, CL-023 | Sales-minus-expenses estimate, component/gram totals, and reactive XML summary. |
| [CL-025](issues/CL-025.md) | Story | Export a complete trip report as CSV | Role B | M3 | CL-020, CL-024 | Safe UTF-8 CSV, all entries/totals, document picker, and deterministic report tests. |

## CL-005 — Synchronization, authorization, and data security

| ID | Type | Title | Role | Milestone | Dependencies | Scope |
|---|---|---|---|---|---|---|
| [CL-026](issues/CL-026.md) | Task | Enforce business isolation and trip permissions with RLS | Shared | M3 | CL-009, CL-012, CL-017, CL-020, CL-021, CL-022, CL-023 | Least-privilege policies/RPCs and a direct Postgrest two-business authorization matrix. |
| [CL-027](issues/CL-027.md) | Task | Implement simple dirty-flag sync with a full business pull | Role A | M3 | CL-008, CL-026 | Dirty push by UUID, full authorized pull, clean merge, dirty preservation, tombstones, and conflicts. |
| [CL-028](issues/CL-028.md) | Story | Add connectivity sync, manual controls, and visible sync status | Role A | M3 | CL-010, CL-027 | Role A unique WorkManager/scheduling plus Role B manual Sync and status UI. |
| [CL-029](issues/CL-029.md) | Story | Integrate connected trip lifecycle and conflict recovery | Shared | M3 | CL-020, CL-027, CL-028 | Authoritative lifecycle reconciliation and explicit trip-level Use server/Keep local recovery. |

## CL-006 — UI quality, validation, and demonstration

| ID | Type | Title | Role | Milestone | Dependencies | Scope |
|---|---|---|---|---|---|---|
| [CL-030](issues/CL-030.md) | Story | Polish validated XML forms, accessibility, and UI state handling | Role B | M4 | CL-013, CL-016, CL-019, CL-025, CL-028, CL-029 | Existing-screen validation, accessibility, state restoration, and error/read-only consistency. |
| [CL-031](issues/CL-031.md) | Task | Run end-to-end MVP, offline, and security regression | Shared | M4 | CL-014, CL-025, CL-029 | Full role/business/network matrix, migrations, reports/deletion, fixes, and go/no-go evidence. |
| [CL-032](issues/CL-032.md) | Task | Rehearse the demo and complete release hardening handoff | Shared | M4 | CL-030, CL-031 | Two rehearsals, APK/fixtures/setup evidence, limitations, and production hardening. |

## Milestone and ownership check

| Milestone | Child issues | Gate |
|---|---:|---|
| M1 Foundation | 5 | Build/config/contracts plus authenticated session path. |
| M2 Offline Core | 11 | Membership and complete offline operational/financial workflows. |
| M3 Connected MVP | 7 | Account completion, RLS/sync/conflicts, and CSV. |
| M4 Validation | 3 | Quality, regression, demo buffer, and handoff. |

Among the 26 child issues, **Role A leads 7 deeper data/domain/sync issues, Role B leads 9 Android/identity/reporting issues, and 10 are shared**. Shared L issues contain explicit work for both roles. This balances complexity and integration responsibility rather than allocating all backend work to one student or all screens to the other.

## MVP boundary

Included: full account lifecycle, one Owner business with Captain invite/join, per-business RLS, vessels, trip/catch/expense/sale CRUD, offline persistence, manual/connectivity sync, one active-trip Captain writer, submitted immutability, trip estimate, search/filter/sort, and CSV.

Excluded: realtime WebSockets, GPS/maps/weather/photos/hardware, crew shares, maintenance, advanced analytics, simultaneous multi-device editing, marketplace/payments, PDF, and regulatory reporting. Development-only disabled email confirmation is explicitly revisited as production hardening in `CL-032`.
