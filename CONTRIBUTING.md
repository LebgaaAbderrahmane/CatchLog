# Contributing to CatchLog

## Before starting

1. Read the [Project Definition](docs/01_PROJECT_DEFINITION.md), [Architecture](docs/03_ARCHITECTURE.md), and [Team Roles](docs/project-management/ROLES.md).
2. Choose an issue whose dependencies are complete and whose scope fits your selected role.
3. Assign the issue and move it to In progress.
4. Agree on shared model/API changes before implementing them in parallel.

## Development rules

- Use the Gradle wrapper and documented JDK/Android SDK.
- Keep domain rules free of Android, Room, Ktor, and Supabase imports.
- Keep Supabase calls out of Activities, Fragments, Adapters, and ViewModels.
- Preserve offline writes locally before attempting synchronization.
- Never silently overwrite dirty local data during pull sync.
- Enforce authorization through RLS, not only Android visibility.
- Never commit credentials, service-role keys, real customer exports, or generated build output.
- Update documentation and tests with the behavior they describe.

## Verification

Run the relevant tests for every change. Before requesting review, run as applicable:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest   # requires a running emulator/device
```

Supabase changes also require the policy tests described in [Testing and Validation](docs/08_TESTING.md). Record exactly what was and was not run in the pull request.

## Pull requests

Follow [Git Workflow](docs/09_GIT_WORKFLOW.md), link the issue, keep the change focused, include synthetic-data screenshots for UI, and request review from the other team member. Use squash merge after approval and passing checks.

## Documentation and contributions

Update your contribution record through linked issues and PRs. Both members review shared contracts, destructive actions, migrations, security changes, and the final demonstration regardless of their primary role.
