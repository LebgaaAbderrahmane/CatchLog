# Supabase Backend

This directory is reserved for reproducible CatchLog backend migrations and server-side functions. **The initial foundation does not create or configure a remote Supabase project.**

## Planned components

- Postgres tables for businesses, profiles, Captain invites, vessels, trips, catches, expenses, and sales.
- Trusted registration/invitation functions.
- RLS policies implementing the matrix in `docs/04_DATA_AND_SYNC.md`.
- A `delete-account` Edge Function using a verified caller JWT and server-only admin credentials.

## Migration workflow

1. Create a **development** Supabase project through the dashboard.
2. Install/use Supabase CLI as described in `docs/07_SETUP.md`.
3. Link the CLI to the development project.
4. Add forward-only SQL files under `migrations/` through their assigned issues.
5. Review migrations and RLS tests before `db push`.
6. Never edit an already-shared applied migration without coordinating a corrective migration.

Example commands, only after the files and credentials exist:

```bash
npx supabase@latest login
npx supabase@latest link --project-ref YOUR_PROJECT_REF
npx supabase@latest db push
```

## Development settings

Email confirmation may be disabled only in the development project to simplify the four-week demo. This must be visibly documented and reversed with an appropriate confirmation flow before production. Do not weaken RLS or use the service-role key in Android to simplify development.

## Verification

Apply migrations from a clean development database and execute the anonymous/Owner/Captain/cross-business tests in `docs/08_TESTING.md`. Database implementation is not considered complete merely because tables appear in the dashboard.
