# Database Migrations

Migration files are added by the backend/data issues in the project backlog. Apply in filename order (`supabase db push` or `supabase db reset` locally).

## Current migrations

| Order | File | Issue | Purpose |
|---:|---|---|---|
| 1 | `20261220090000_initial_catchlog_schema.sql` | `CL-009` | Tables, constraints, indices, triggers, RLS baseline, and narrow own-profile/business/invite policies. |
| 2 | `20261220091000_membership_rpcs.sql` | `CL-009` / `CL-012` | Transactional Owner registration/business creation and Captain invite/join RPCs with revoked public grants. |
| 3 | `20261220100000_membership_rpc_business_owner.sql` | `CL-011` | Forward migration including `business_owner_id` in registration RPC responses for the Android membership cache. |
| 4 | `20261220110000_operational_rls_and_lifecycle.sql` | `CL-026` | Operational grants/RLS policies, trip/entry lifecycle and immutability triggers, tombstone finality, vessel delete guard, and server timestamps on insert/no-op updates. |

## Naming

```text
YYYYMMDDHHMMSS_descriptive_action.sql
```

Coordinate timestamps to avoid duplicates. Each migration must state its purpose, be forward-only after sharing, and include relevant constraints, indexes, timestamp triggers, RLS policies, and grants.

## Required review

- UUID/default and foreign-key behavior.
- Owner/Captain/business access matrix.
- Trip state and parent-entry permissions.
- Soft-delete/tombstone behavior.
- Timestamp behavior during upsert and pull.
- Registration invite atomicity.
- Account-deletion foreign-key behavior.
- Negative tests across two businesses and anonymous access.

Do not insert real customer data or secrets into seed migrations. Synthetic development seed data belongs in a separate clearly marked file.
