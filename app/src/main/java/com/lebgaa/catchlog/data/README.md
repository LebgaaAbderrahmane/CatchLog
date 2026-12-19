# Data Layer

Planned packages:

- `local/` — Room entities, DAOs, relations, migrations, and local tests (Role A).
- `sync/` — dirty-record tracking, push/full-pull engine, and retry behavior (Role A).
- `remote/` — Supabase DTOs, mappers, and PostgREST adapters (shared contracts; Role A operational data).
- `auth/` — Supabase Auth and account repositories (Role B).
- `repository/` — implementations of shared domain-facing repository contracts.

No data implementation is included in the Gradle foundation. UI classes must not depend directly on Room DAOs or Supabase query builders.
