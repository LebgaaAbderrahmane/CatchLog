# CL-026 Operational RLS and Lifecycle Matrix

Synthetic, disposable local verification for `CL-026`. These scripts never touch hosted data and contain no real credentials or personal data. `00_setup.sql` creates local `anon`/`authenticated`/`authenticator` roles plus a Supabase-compatible `auth.uid()` harness; `40_postgrest_matrix.py` uses a clearly labeled local test JWT secret that must never be used outside this disposable test.

## 1. Direct PostgreSQL 17 RLS/trigger matrix

From the repository root:

```bash
docker network create catchlog-cl026-net 2>/dev/null || true
docker run --rm -d --name catchlog-cl026-db --network catchlog-cl026-net \
  -e POSTGRES_PASSWORD=postgres \
  -v "$PWD/supabase:/supabase:ro" \
  postgres:17-alpine

# wait for readiness, then apply schema in order + fixtures + assertions
docker exec catchlog-cl026-db psql -U postgres -v ON_ERROR_STOP=1 -f /supabase/tests/cl026/00_setup.sql
for f in supabase/migrations/*.sql supabase/tests/cl026/10_fixtures.sql; do
  docker exec catchlog-cl026-db psql -U postgres -v ON_ERROR_STOP=1 -f "/$f"
done
docker exec catchlog-cl026-db psql -U postgres -v ON_ERROR_STOP=1 -f /supabase/tests/cl026/20_rls_matrix.sql
docker exec catchlog-cl026-db psql -U postgres -v ON_ERROR_STOP=1 -f /supabase/tests/cl026/30_account_lifecycle.sql
```

Expected final markers: `CL026_OPERATIONAL_RLS_MATRIX_OK` and `CL026_ACCOUNT_LIFECYCLE_OK`.

## 2. Real PostgREST HTTP/JWT matrix

On a **fresh** fixture database (rerun the fixture setup above), start local PostgREST:

```bash
docker run --rm -d --name catchlog-cl026-pgrst --network catchlog-cl026-net -p 3000:3000 \
  -e PGRST_DB_URI='postgres://authenticator:authpass@catchlog-cl026-db:5432/postgres' \
  -e PGRST_DB_SCHEMAS='public' \
  -e PGRST_DB_ANON_ROLE='anon' \
  -e PGRST_JWT_SECRET='super-secret-jwt-token-with-at-least-32-characters-long' \
  -e PGRST_DB_USE_LEGACY_GUCS='false' \
  -e PGRST_SERVER_HOST='0.0.0.0' \
  postgrest/postgrest:v12.2.3

python3 supabase/tests/cl026/40_postgrest_matrix.py
```

Expected marker: `CL026_POSTGREST_MATRIX_OK (all HTTP/JWT assertions passed)`. This exercises real PostgREST requests with signed Owner, assigned Captain, other Captain, other-business, unassigned, and anonymous roles.
