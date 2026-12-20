# Supabase Backend

This directory contains the reproducible CatchLog database migrations, development Auth configuration, and server-side function area. The repository itself never creates or configures a hosted Supabase project and never stores remote credentials.

## Implemented baseline

- `config.jsonc` — local development Supabase CLI configuration with email/password Auth, minimum password length 8, and development-only email confirmation disabled.
- `migrations/20261220090000_initial_catchlog_schema.sql` — all eight tables, constraints, indices, `updated_at` triggers, RLS baseline, and narrow own-profile/business/Owner-invite policies.
- `migrations/20261220091000_membership_rpcs.sql` — `register_owner`, `register_captain`, and `create_captain_invite` security-definer RPCs.
- `migrations/20261220100000_membership_rpc_business_owner.sql` — forward response field for the complete Business cache mapping (`CL-011`).
- `functions/` — reserved for the secured `delete-account` Edge Function in `CL-014`.

- `migrations/20261220110000_operational_rls_and_lifecycle.sql` — `CL-026` operational grants/RLS policies, lifecycle/immutability triggers, and tombstone/vessel guards.
- `tests/cl026/` — reproducible local PostgreSQL 17 RLS matrix and PostgREST HTTP/JWT authorization matrix.

`CL-026` operational policies are implemented; the committed tests under `tests/cl026/` document the two-business Owner/Captain/cross-business matrix.

## Migration workflow

1. Create or open the **development** Supabase project in the dashboard.
2. Enable email/password Auth. Disable email confirmation only in the development project for the MVP demo; production must enable it and handle check-email state.
3. Copy the project URL and publishable/anon key into untracked `local.properties` only.
4. Link the CLI and push the ordered migration files:

```bash
npx supabase@latest link --project-ref YOUR_PROJECT_REF
npx supabase@latest db push
```

5. Never edit an already-applied shared migration silently. Add a new forward migration and coordinate timestamps with the other owner.
6. Never deploy or embed the service-role key in Android. Function secrets belong only in Supabase function secrets.

## Development settings

Email confirmation may be disabled only in the development project to simplify the four-week demo. This is documented in `docs/22_CL-009_IMPLEMENTATION.md` and must be reversed with an appropriate confirmation flow before production. Do not weaken RLS or use the service-role key in Android to simplify development.

## Verification

Apply migrations from a clean database and verify unauthenticated denial plus Owner/Captain/cross-business behavior. `docs/22_CL-009_IMPLEMENTATION.md` records local PostgreSQL 17 verification for the baseline; `docs/27_CL-026_OPERATIONAL_RLS.md` and `tests/cl026/` record the local PostgreSQL and PostgREST RLS matrix evidence; `CL-031` will repeat it against the configured development project.

## Synthetic development seed

`seeds/seed_dev.py` creates clearly marked synthetic demo fixtures (two businesses, Owners/Captains, vessels, Draft/Active/Submitted trips, catches, expenses, sales) using the Admin API and PostgREST service-role access. It is development/demo-only and requires `SUPABASE_URL` plus server-only `SUPABASE_SERVICE_ROLE_KEY` environment variables; no key is stored in the repository or Android. See `seeds/README.md` for the demo accounts and usage.
