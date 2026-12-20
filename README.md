# CatchLog

CatchLog is an offline-first Android application that helps small fishing businesses record trips, catches, expenses, and sales, then understand the estimated financial result of each trip.

> **Repository status:** foundation plus identity/membership vertical slice implemented through `CL-007`, `CL-008`, `CL-009`, `CL-010`, `CL-011`, `CL-012`, `CL-015`, `CL-017`, and `CL-024`. Vessel/trip/entry CRUD screens, synchronization, CSV export, account deletion, and validation hardening remain in the linked backlog; this README does not claim that the MVP is complete.

## MVP in one paragraph

An Owner creates a fishing business and invites Captains. A Captain records assigned trips while offline, including catches, expenses, and sales. Data is stored in Room first and synchronized with Supabase when connectivity is available. Each active trip has one Captain editor, which keeps synchronization predictable. Owners can review business trips and their financial summaries. The MVP also includes the complete account lifecycle, validated forms, search/filter/sort, and CSV export.

## Technology

- Kotlin and XML Views
- MVVM with repositories and explicit domain rules
- Room/SQLite for offline persistence
- Supabase Auth and Postgres/PostgREST for identity and synchronization
- Supabase Row Level Security for business-data isolation
- WorkManager for connectivity-constrained synchronization
- View Binding, RecyclerView, and Material components

The exact dependency versions and the reasons for choosing them are in [Technology Stack](docs/06_TECHNOLOGY_STACK.md).

## Open in Android Studio without Supabase errors

### Requirements

- A current stable Android Studio version supporting AGP 8.13
- JDK 17 for Gradle (select the system JDK 17 even if Android Studio's own runtime is newer)
- Android SDK Platform 36
- Android SDK Build Tools 36.0.0

### Steps

1. Clone the repository:

   ```bash
   git clone https://github.com/LebgaaAbderrahmane/CatchLog.git
   cd CatchLog
   ```

2. In Android Studio, select **File → Open** and choose this repository root—the directory containing `settings.gradle.kts`.
3. Allow Android Studio to use the Gradle wrapper and its embedded JDK 17.
4. Wait for Gradle Sync, then run the `app` configuration on an emulator or device.

The initial application does not require Supabase credentials to compile or display its placeholder screen. Real authentication and synchronization require the configuration described in [Setup Guide](docs/07_SETUP.md).

### Command-line verification

With `ANDROID_HOME` or `ANDROID_SDK_ROOT` configured:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Do not use a system Gradle installation; the wrapper pins the tested version.

## Repository map

```text
app/                         Android application module
  src/main/java/             Kotlin source code
  src/main/res/              XML layouts, values, and drawables
  src/test/                  Local JVM tests
  src/androidTest/           Device/instrumented tests
docs/                        Product, architecture, setup, testing, and delivery guides
  project-management/        Roles, roadmap, epics, stories, and task definitions
supabase/                    Backend setup notes and database migration sources
.github/                     Issue/PR templates and CI workflow
gradle/                      Gradle wrapper and version catalog
```

See [Documentation Index](docs/README.md) for the complete reading order.

## Project management

- [Four-week plan](docs/project-management/FOUR_WEEK_PLAN.md)
- [Epics and backlog](docs/project-management/BACKLOG.md)
- [Roles and issue ownership](docs/project-management/ROLES.md)
- [GitHub Issues](https://github.com/LebgaaAbderrahmane/CatchLog/issues)

Ownership is fixed: **Role A — LebgaaAbderrahmane** owns offline data, domain, sync, security/RLS, release verification, and 12 child issues; **Role B — Moumennjr** owns Android workflows, identity, entries, reporting, and 14 child issues. Every child issue has one owner; epics are unowned summaries.

## Security and secrets

Never commit `local.properties`, Supabase service-role keys, passwords, tokens, or production database exports. The Android app may contain only the project URL and publishable/anon key; it remains safe only when Row Level Security is correctly enabled and tested. The service-role key is reserved for server-side Supabase functions.

## Current non-goals

Realtime WebSockets, continuous GPS, maps, weather, photographs, vessel hardware, regulatory logbooks, crew-share calculations, maintenance tracking, marketplaces, payments, and simultaneous multi-device trip editing are outside the four-week MVP.

## Contributing

Read [Contributing Guide](CONTRIBUTING.md) and [Git Workflow](docs/09_GIT_WORKFLOW.md) before changing code. Keep changes linked to an issue, small enough to review, and covered by the tests specified in that issue.
