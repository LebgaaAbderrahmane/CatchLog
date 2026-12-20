# CL-026 — Operational RLS Policies, Grants, and Lifecycle Invariants

| Item | Value |
|---|---|
| Issue | `CL-026` — Enforce business isolation and trip permissions with RLS (`#20`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Implemented; local PostgreSQL 17 matrix and real PostgREST HTTP/JWT matrix passed |
| Branch | `feature/CL-026-operational-rls` |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |

## Delivered

Migration `supabase/migrations/20261220110000_operational_rls_and_lifecycle.sql` adds least-privilege operational grants, RLS policies, helper functions, server-managed timestamps, and invariant triggers. Earlier migrations (`CL-009`, `CL-011`, `CL-012`) remain unchanged.

### Table grants

| Table | `authenticated` privileges | Hard `DELETE` |
|---|---|---|
| `profiles` | `SELECT`; `UPDATE(full_name, phone)` (baseline) | denied |
| `businesses` | `SELECT` (baseline) | denied |
| `captain_invites` | `SELECT` Owner-own-business only (baseline) | denied |
| `vessels` | `SELECT, INSERT, UPDATE` | denied |
| `trips` | `SELECT, INSERT, UPDATE` | denied |
| `catch_entries` | `SELECT, INSERT, UPDATE` | denied |
| `expenses` | `SELECT, INSERT, UPDATE` | denied |
| `sales` | `SELECT, INSERT, UPDATE` | denied |

`anon` has no table privileges. Synchronized history is tombstoned through `UPDATE`, never physically deleted by clients. Invite creation/consumption and membership setup stay behind the existing `SECURITY DEFINER` RPCs.

### RLS policy matrix

| Table | SELECT | INSERT | UPDATE |
|---|---|---|---|
| `vessels` | Owner **or** Captain of current business; includes tombstones for sync | Owner, `business_id = current_business_id()` | Owner, own business |
| `trips` | Owner: all current-business trips (incl. tombstones). Captain: only `captain_id = auth.uid()` assigned trips in current business | Captain, `business_id = current_business_id()`, `captain_id = auth.uid()`, `status = 'DRAFT'`, `submitted_at is null`, active same-business vessel | Captain, own assigned trip in current business; triggers enforce lifecycle/freeze |
| `catch_entries`, `expenses`, `sales` | Owner: all current-business entries. Captain: entries whose parent trip is assigned to `auth.uid()` in current business | Captain, own business, parent trip editable (Draft/Active, nondeleted, assigned to self) | Captain, own business, parent trip assigned to self; triggers enforce parent status/tombstone rules |
| `profiles` | Own profile only (baseline) | denied | Own `full_name`/`phone` only (baseline) |
| `businesses` | Own business only (baseline) | denied | denied |
| `captain_invites` | Owner of own business only (baseline) | denied | denied |

Stable `SECURITY DEFINER` helper functions with `search_path = ''` prevent recursive/RLS-dependent checks: `vessel_is_active_in_business(uuid, uuid)`, `trip_is_assigned_to_current_captain(uuid)`, `trip_is_editable_by_current_captain(uuid)`. Execute is granted to `authenticated` only; trigger functions have execute revoked from `public`/`anon`/`authenticated`.

### Lifecycle, immutability, and tombstone enforcement

- **Trip transitions (trigger `enforce_trip_invariants`)**: only `DRAFT -> ACTIVE -> SUBMITTED`; `DRAFT -> SUBMITTED` and backward transitions raise `invalid_trip_transition`. Start requires an active same-business vessel; submission requires at least one nondeleted catch and one nondeleted sale (`submission_requires_entries`) and sets `submitted_at = now()` server-side.
- **Submitted freeze**: Submitted trips reject every changing update (`submitted_trip_immutable`); Submitted/tombstoned-parent children reject every changing update (`submitted_entry_immutable`). Identical no-op updates (e.g. idempotent sync retries) succeed without changing server `updated_at`.
- **Immutable fields**: `id`, `business_id`, `created_at`; for trips `trip_reference`, `captain_id`, `captain_name_snapshot`; for entries `trip_id`. Only exception: auth-user `ON DELETE SET NULL` may clear `captain_id` on `SUBMITTED` history (preserving `captain_name_snapshot`); Draft/Active Captain deletion remains blocked. (`immutable_field`, `captain_immutable`.)
- **Vessel delete guard**: tombstoning a vessel referenced by a nondeleted trip raises `vessel_in_use` (`23503`) and leaves both rows unchanged.
- **Trip Draft delete**: tombstoning a Draft trip tombstones all nondeleted catch/expense/sale children in the same database statement/transaction.
- **Tombstones are final**: tombstoned vessels/trips/entries cannot be resurrected or edited (`tombstone_immutable`); identical retries remain acceptable no-ops. Submitted rows are already immutable.
- **Server timestamps**: `BEFORE INSERT` triggers set `updated_at = now()` on all eight tables; `BEFORE UPDATE` sets `now()` only when content changes, so identical retries do not create false conflict timestamps.

### Sync ordering note for CL-027/CL-029

Because direct inserts require a DRAFT trip and submitted children reject new writes, a locally created trip that is already ACTIVE/SUBMITTED before its first sync cannot be sent as a single submitted upsert followed by child inserts. Sync must stage new trips as DRAFT, push entries (and tombstones) while the remote trip is editable, and then push the forward status transition. Tombstoned-never-synced local trips can be inserted as DRAFT tombstones; their never-created children do not need remote inserts. This maps directly to the `CL-020`/`CL-029` server lifecycle rules.

## Verification

Local PostgreSQL 17 and PostgREST 12.2.3 fixtures are committed under `supabase/tests/cl026/` (see its README for exact reproducible commands). Two synthetic businesses, Owners, two Captains in Business A, one Captain in Business B, and one unassigned Captain cover the full matrix.

Verified:

- `00_setup.sql` + all migrations + `10_fixtures.sql` apply cleanly on an empty PostgreSQL 17 instance.
- `20_rls_matrix.sql`: **`CL026_OPERATIONAL_RLS_MATRIX_OK`** — anonymous denial; Owner A/B cross-business isolation; Captain A1/A2 trip/entry isolation; unassigned Captain sees no operational rows; Owner read-only on trips/children; Captain vessel read-only; vessel owner CRUD, delete guard, immutable tombstones; trip Draft/Active edits, start, backward/empty/successful submission, submitted freeze, no-op retry, Draft tombstone cascade; child add/update/tombstone/immutability/rejection rules; profile column protection; invite RPC boundaries.
- `30_account_lifecycle.sql`: **`CL026_ACCOUNT_LIFECYCLE_OK`** — Captain with only submitted history can be deleted and keeps snapshot/trip rows with `captain_id = null`; Captain with open trips cannot be deleted; Owner deletion cascades business data and unassigns Captains while preserving their auth accounts.
- `40_postgrest_matrix.py` against real PostgREST HTTP with signed JWTs: **`CL026_POSTGREST_MATRIX_OK`** — signed Owner/Captain/other-Captain/other-business/unassigned/anon requests verify scoped reads, RLS policy errors on invalid inserts, `vessel_in_use`, `submitted_trip_immutable`, `submission_requires_entries`, `immutable_field`, `submitted_entry_immutable`, tombstone immutability, zero-row cross-business updates, profile column denial, Owner invite RPC success, and Captain/anon invite RPC denial.

Residual verification not done in this environment: applying to a hosted Supabase project with real Auth-issued JWTs (no hosted credentials are configured). The local PostgREST matrix uses the same JWT claims/role mechanism and exact migrations.
