# CL-007 — Android Baseline Implementation Record

| Item | Value |
|---|---|
| Issue | `CL-007` — Bootstrap the Android app and quality checks (`#1`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; baseline tests verified |
| Branch | `feature/CL-007-baseline` |

## Delivered

- Single `:app` module with Kotlin, XML Views, ViewBinding, Fragments, ViewModel, and coroutines/Flow.
- Package boundaries for `data` (including `local`, `fake`, `repository`, and `sync` notes), `domain`, `ui`, `workers`, plus README boundary notes.
- Launcher path now uses `MainActivity` → `LauncherFragment` → `LauncherViewModel` with a `StateFlow` UI state and ViewBinding instead of direct Activity-only state.
- Debug Supabase URL/publishable key read from untracked `local.properties` or environment, with empty values valid for the placeholder build. No service-role key is present.
- Version catalog, JDK 17/Gradle configuration, minSdk 26/targetSdk 36, formatting via `.editorconfig`, and Android CI workflow retained.
- Added a trivial JVM test (`LauncherViewModelTest`) and retained the launcher instrumentation test (`MainActivityTest`).

## Verification

Commands run with JDK 17 and the Android 36 platform/build-tools:

```bash
./gradlew --no-daemon :app:assembleDebug :app:testDebugUnitTest
./gradlew --no-daemon :app:lintDebug :app:assembleDebugAndroidTest
```

- Debug APK assembled and unit tests passed (including `LauncherViewModelTest`).
- Lint passed.
- Instrumented test APK assembled; launcher smoke test recorded in the PR evidence.

## Scope boundary

Product authentication, business membership, Room screens, synchronization, financial reports, CSV export, and account deletion remain separate backlog issues. `local.properties` is intentionally untracked.
