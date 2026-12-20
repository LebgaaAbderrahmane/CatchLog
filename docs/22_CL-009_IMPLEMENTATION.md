# CL-009 — Supabase Schema, Baseline Policy, and Development Configuration

| Item | Value |
|---|---|
| Issue | `CL-009` — Create the Supabase development environment and cloud schema (`#3`) |
| Owner | Role B — Moumennjr |
| Status | Schema, baseline policies, RPCs, and development configuration implemented; local PostgreSQL verification passed |
| Branch | `feature/CL-009-supabase-schema` |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |

## Delivered

### Ordered forward-only migrations

- `supabase/migrations/20261220090000_initial_catchlog_schema.sql`
  - `businesses`, `profiles`, `captain_invites`, `vessels`, `trips`, `catch_entries`, `expenses`, and `sales`.
  - UUID primary keys, UTC `timestamptz`, server-managed `updated_at` triggers, business/trip foreign keys, partial active-vessel name uniqueness, integer `bigint` minor-unit money, integer `bigint` gram weights, positive checks, status/category checks, optional/required text limits, and Draft-only trip tombstone checks.
  - RLS enabled on all eight tables with deny-by-default grants: anonymous/no-grant access denied; operational table grants are intentionally deferred to `CL-026`.
  - Narrow baseline policies: own profile select/update (`full_name`, `phone` only through column grants), assigned-business select, and Owner-only business invite select.
- `supabase/migrations/20261220091000_membership_rpcs.sql`
  - `register_owner(p_full_name, p_business_name, p_currency_code)` creates exactly one business and `OWNER` profile transactionally for `auth.uid()`.
  - `register_captain(p_full_name, p_invite_code)` locks and consumes a valid unused unexpired invite, then creates one `CAPTAIN` membership atomically.
  - `create_captain_invite()` is Owner-only, derives the business from `auth.uid()`, and returns a random 24-hour single-use code.
  - All RPCs are `SECURITY DEFINER`, use an empty `search_path`, reject `auth.uid() is null`, never accept user/role/business IDs, and revoke execute from `public`/`anon`.

### Local/remote mapping

The canonical field names remain in `docs/16_MVP_CONTRACT.md`. Room and Postgres use snake_case columns; Kotlin/domain uses camelCase.

| Domain | Room column | Remote column/table | Mapping rule |
|---|---|---|---|
| `id` | `id` | `id` (`uuid`) | Client-generated UUIDs for synchronized records; stable across retries. Server RPC defaults use UUID v4 for business/invite creation. |
| `createdAt` | `created_at` | `created_at` (`timestamptz`) | Set at first local/server creation. |
| `localUpdatedAt` | `local_updated_at` | *not in Postgres* | Local-only write timestamp. |
| `remoteUpdatedAt` | `remote_updated_at` | `updated_at` (`timestamptz`) | Server trigger-managed authoritative timestamp; mapped to UTC epoch ms in DTOs. |
| `syncState` | `sync_state` | *not in Postgres* | Local-only dirty/sync metadata. |
| `lastSyncError` | `last_sync_error` | *not in Postgres* | Local-only safe error code. |
| `deletedAt` | `deleted_at` | `deleted_at` (`timestamptz`) | Operational tombstones on vessels/trips/catches/expenses/sales only. |
| `Profile` | `profiles` | `profiles` | `id`, `full_name`, `phone`, `business_id`, `role`; role/business pair null when unassigned. |
| `Business` | `businesses` | `businesses` | `id`, `owner_id`, `name`, fixed `currency_code`; owner and currency immutable via trigger. |
| `CaptainInvite` | *not cached* | `captain_invites` | Remote-only; `code`, `expires_at`, `used_at`, `used_by`; never publicly enumerable. |
| `Vessel` | `vessels` | `vessels` | `business_id`, `name`, `registration_number`, `notes`, tombstone. Case-insensitive active name unique per business. |
| `Trip` | `trips` | `trips` | `business_id`, `trip_reference`, `vessel_id`, `captain_id`, `captain_name_snapshot`, `status`, `departure_at`, `return_at`, `general_area`, `notes`, `submitted_at`, tombstone. |
| `CatchEntry` | `catch_entries` | `catch_entries` | `business_id`, `trip_id`, `species`, `weight_grams`, `quality_grade`, `notes`, tombstone. Composite FK keeps child business equal to parent trip. |
| `Expense` | `expenses` | `expenses` | `business_id`, `trip_id`, `category`, `amount_minor`, `note`, `incurred_at`, tombstone. |
| `Sale` | `sales` | `sales` | `business_id`, `trip_id`, `species`, `weight_grams`, `buyer_name`, `total_amount_minor`, `sold_at`, tombstone. |

Foreign-key lifecycle behavior for `CL-014`:

- Owner `auth.users` deletion cascades the owned business and operational rows; a business-delete trigger sets remaining Captains' `business_id` and `role` to `null`, preserving their Auth accounts as unassigned.
- Captain `auth.users` deletion sets `trips.captain_id` to `null`. The trip check constraint still requires a Captain for Draft/Active trips, so incomplete Captain deletion is rejected unless submitted history is the only remaining data; `captain_name_snapshot` is retained.
- Deleting a business cascades vessels, trips, entries, invites, and profiles' membership references; the Edge Function in `CL-014` owns the trusted deletion flow.

### Development Auth configuration

`supabase/config.jsonc` is the reproducible local development configuration (Supabase CLI current JSONC format). It sets:

- Email/password Auth enabled with signup allowed and anonymous sign-ins disabled.
- `minimum_password_length = 8` to match the app contract.
- `auth.email.enable_confirmations = false` **for development only** so the acquisition/demo signup path can log in immediately. Production hardening must enable email confirmations and handle the check-email state before release (`CL-032`).
- No service-role key, secrets, or remote project credentials are committed. For a host development project, configure the same Auth settings in the Supabase dashboard and put only the project URL and publishable/anon key in untracked `local.properties` or environment variables.

## Verification evidence

Migrations were applied from an empty PostgreSQL 17 instance with Supabase-compatible `auth.uid()`, `anon`, and `authenticated` role fixtures:

```text
MIG1_OK
MIG2_OK
```

Verified in that clean instance:

- All eight tables exist, all eight have `relrowsecurity = true`, and `anon` has no table privileges.
- Owner A registered with one business/profile; Owner B got a distinct business and could not see Business A's invite.
- Captain A joined using Owner A's invite and received `CAPTAIN` + Business A membership.
- Captain A could see own profile/business and got zero rows from `captain_invites`.
- Anonymous access was rejected with `permission denied` (no grants).
- Own profile `full_name`/`phone` update succeeded through the column grant; operational tables have no authenticated grants until `CL-026`.
- Trip/vessel inserts with valid business/trip references succeeded; negative checks are in the migration constraints.

`supabase/config.jsonc` was generated from the installed Supabase CLI schema and edited for the project id, password minimum, and seed setting. Applying the migrations to the shared hosted development project still requires project credentials that are intentionally not stored in this repository:

```bash
npx supabase@latest link --project-ref YOUR_PROJECT_REF
npx supabase@latest db push
```

## Scope boundary

- `CL-026` will add operational RLS policies/grants and the complete cross-business authorization matrix.
- `CL-011`/`CL-012` consume the Auth/session and membership RPC boundaries from this schema.
- No realtime publications, storage buckets, service-role keys in Android, production deployment, or hosted seeds are included.
