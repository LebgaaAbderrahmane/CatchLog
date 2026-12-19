# Database Migrations

Migration files are added by the backend/data issues in the project backlog.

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
