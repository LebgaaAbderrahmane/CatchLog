# CatchLog Agent and Developer Guide

## Project status

This repository starts as a documented Gradle foundation. Do not claim planned MVP features are implemented until their acceptance criteria and tests pass. Keep the four-week scope strict.

## Architecture and ownership

- Kotlin + XML Views, MVVM, repositories, Room local source, Supabase Auth/PostgREST, WorkManager sync.
- Role A: `data/local`, `data/sync`, `domain`, sync workers, operational DB/domain tests.
- Role B: `ui`, `res`, identity/profile flows, CSV reporting, UI tests, account-deletion function.
- Shared: domain/repository contracts, DTOs, app wiring, Supabase migrations, integration and security review.

Read `docs/16_MVP_CONTRACT.md` before changing fields, permissions, repository signatures, or error types. See `docs/project-management/ROLES.md` before changing ownership boundaries.

## Build and test

Use JDK 17 and Android SDK 36. From the repository root:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:connectedDebugAndroidTest  # only with emulator/device
```

Use the wrapper, not a system Gradle. `local.properties` supplies SDK and Supabase settings and is intentionally untracked. Empty Supabase values are valid only for the placeholder build.

## Mandatory boundaries

- UI never contains SQL, PostgREST calls, sync loops, or financial calculations.
- Domain code has no Android/Room/Supabase imports.
- Room business writes and dirty/sync metadata updates are transactional.
- Synchronized records use stable UUIDs and tombstones; retries must be idempotent.
- MVP pull sync retrieves the full authorized small dataset and never silently overwrites dirty local records.
- Only the assigned Captain edits an editable trip; Owners read; Submitted is immutable.
- RLS protects every exposed remote table. UI role checks are not security.
- Never ship the Supabase service-role key or accept an arbitrary user ID for deletion.
- Money uses minor-unit integers and weight uses grams.

## Documentation and issues

Work issue-first. Read `docs/project-management/BACKLOG.md` and the relevant file in `docs/project-management/issues/`. Update `docs/` in the same change as any altered requirement, architecture, setup, test, or workflow. Keep examples synthetic and do not add credentials to issues or documentation.

## Scope control

Do not add realtime, GPS, maps, weather, photos, hardware, crew-share calculations, maintenance, payments, marketplaces, regulatory claims, or simultaneous multi-device editing to the MVP. CSV is the MVP export format. Production hardening items must be labeled rather than silently treated as complete.
