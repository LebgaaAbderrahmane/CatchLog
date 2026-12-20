# Supabase Backend

This directory contains the reproducible CatchLog database migrations, development Auth configuration, and server-side function area. The repository itself never creates or configures a hosted Supabase project and never stores remote credentials.

## Implemented baseline

- `config.jsonc` — local development Supabase CLI configuration with email/password Auth, minimum password length 8, and development-only email confirmation disabled.
- `migrations/20261220090000_initial_catchlog_schema.sql` — all eight tables, constraints, indices, `updated_at` triggers, RLS baseline, and narrow own-profile/business/Owner-invite policies.
- `migrations/20261220091000_membership_rpcs.sql` — `register_owner`, `register_captain`, and `create_captain_invite` security-definer RPCs.
- `migrations/20261220100000_membership_rpc_business_owner.sql` — forward response field for the complete Business cache mapping (`CL-011`).
- `functions/` — reserved for the secured `delete-account` Edge Function in `CL-014`.

`CL-026` adds operational RLS policies/grants and the direct PostgREST cross-business authorization matrix.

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

Apply migrations from a clean database and verify unauthenticated denial plus Owner/Captain/cross-business behavior. `docs/22_CL-009_IMPLEMENTATION.md` records local PostgreSQL 17 verification for the baseline; `CL-026` and `CL-031` record the direct PostgREST RLS matrix evidence.
