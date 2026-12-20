# CL-010 — XML App Shell and Reusable Form Patterns

| Item | Value |
|---|---|
| Issue | `CL-010` — Build the XML app shell and reusable form patterns (`#4`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests, lint, debug APK, and androidTest APK build passed |
| Branch | `feature/CL-010-xml-shell` |

## Delivered

### Navigation shell

- `MainActivity` hosts `NavHostFragment` from `res/navigation/nav_graph.xml`; destination state is restored by Navigation across rotation.
- Placeholder destinations cover: authentication (`AuthPlaceholderFragment`), business setup (`BusinessSetupPlaceholderFragment`), role-aware Owner/Captain landing (`MainPlaceholderFragment`), profile (`ProfilePlaceholderFragment`), sync controls placeholder (`SyncPlaceholderFragment`), and the sample validated form (`SampleFormFragment`).
- `navigateSingleTop` helper prevents duplicate back-stack loops from repeated taps; profile/sync destinations return via system back or the MaterialToolbar up button.
- Owner and Captain landings show distinct role labels/titles/messages from navigation arguments. The placeholder routes will be replaced by `CL-011`/`CL-012` auth and membership flows without changing the shell.

### Reusable UI patterns

- `ScreenState` + `ScreenStateView` render accessible loading, empty, offline, and error/retry panels (`accessibilityLiveRegion`, progress content description, 48dp retry target).
- `ConfirmationDialog` provides an accessible Material confirmation convention; profile placeholder demonstrates it.
- `TextInputLayout` error helpers (`showFieldError`, `clearFieldError`, `clearErrorOnEdit`) map canonical `ValidationCode`/`FieldError` values to string resources; raw messages never come from repositories.
- `FormParsers` provides strict positive whole-number parsing and UTC `YYYY-MM-DD` date parsing/formatting without locale-dependent behavior.
- `UiEvent` documents one-time message events; sample form uses a buffered `Channel` exposed as `Flow` and lifecycle-aware collection.
- Strings are centralized in `res/values/strings.xml`; colors/theme roles and dimensions are centralized in `colors.xml`, `themes.xml`, and `dimens.xml` with 48dp minimum touch targets and readable contrast.

### Sample validated form

- `SampleFormFragment` + `SampleFormViewModel` show inline errors, error clearing per field, disabled inputs/button with progress while submitting, duplicate-submit prevention, and a one-time success event.
- State survives rotation via ViewModel state; text/errors are restored before collectors attach.
- `SampleFormValidator` is pure UI-validation logic using the canonical `FieldError`/`ValidationCode` types.

## Tests

JVM tests added:

- `SampleFormValidatorTest` — required/range/format validation.
- `FormParsersTest` — numeric and strict UTC date parsing.
- `SampleFormViewModelTest` — invalid errors, field error clearing, duplicate-submit prevention, single success event.
- Existing JVM tests remain green.

Instrumented tests added/updated:

- `MainActivityTest` — launcher auth placeholder.
- `AppShellTest` — Owner/Captain landings, business setup route, profile/sync navigation/back behavior, rotation destination restoration.
- `SampleFormTest` — inline error display/clearing, disabled/progress submission and success event, field state across rotation.

Verification commands:

```bash
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon :app:assembleDebug :app:testDebugUnitTest
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon :app:lintDebug :app:assembleDebugAndroidTest
```

Both `testDebugUnitTest` and `lintDebug` plus `assembleDebug`/`assembleDebugAndroidTest` passed. Connected instrumented execution requires a booted emulator/device and is recorded on the PR; no emulator could be booted reliably in this environment.

## Scope boundary

Final auth, business setup/join, vessel/trip CRUD, sync controls, profile/account actions, and CSV remain in later issues. No base Fragment with hidden business logic, DI framework, Compose, or tablet-specific navigation was added.
