# CL-011 — Signup, Login, Logout, and Session Restoration

| Item | Value |
|---|---|
| Issue | `CL-011` — Implement signup, login, logout, and session restoration (`#5`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests, lint, debug APK, and androidTest APK build passed |
| Branch | `feature/CL-011-auth-session` |
| Dependencies | `CL-009`, `CL-010` |

## Delivered

### Supabase Auth/session adapter

- `data/auth/SupabaseClientProvider` creates one Supabase client only when public `SUPABASE_URL`/`SUPABASE_PUBLISHABLE_KEY` values are present. Logging is set to `LogLevel.NONE` so tokens, passwords, and request payloads never reach logcat. Auth config uses SDK session persistence (`SettingsSessionManager`), auto-load/save, and auto-refresh; lifecycle callbacks are disabled to avoid requiring deep-link scheme/host configuration.
- `SupabaseAuthGateway` wraps Supabase Auth (`signUpWith(Email)`, `signInWith(Email)`, `updateUser`, local sign-out) and PostgREST (`register_owner`, `register_captain`, own profile/business reads).
- `SupabaseAuthRepository` implements `AuthRepository` with:
  - Input validation before network calls (`AuthValidator`) using canonical `FieldError`/`ValidationCode`.
  - `login` / registration flows returning only safe `AppError` values; raw backend messages never reach UI.
  - Profile/business caching into Room as `CLEAN` with mapped remote timestamps; cached login profile is restored immediately on cold start and refreshed in the background without overwriting dirty local rows.
  - Offline logout that clears in-memory session/profile via SDK local sign-out with `clearSession` fallback, while preserving cached/pending Room rows so unsynced work is never silently discarded.
  - Explicit signup confirmation behavior: when Supabase returns a user without a session (email confirmation enabled), registration returns success without claiming a logged-in session; the UI shows a check-email state.
  - Local `updateProfile` marks the cached profile `PENDING` for later sync and validates session/input; password change rechecks the current password before updating. Account deletion remains a safe non-successful placeholder until the secured Edge Function in `CL-014`.
- `UnconfiguredAuthRepository` keeps empty-credential placeholder builds launchable: validation still works, network actions return `NetworkRequired`, and no Supabase client is created.
- Forward migration `20261220100000_membership_rpc_business_owner.sql` adds `business_owner_id` to registration RPC responses so the Android cache has complete `Business` fields without an extra request. Verified on clean PostgreSQL 17 apply with Supabase-style roles.

### Session coordination and routing

- `SessionRouteResolver` + `AppSessionViewModel` derive route state from `observeSession()` and `observeProfile()`.
- `MainActivity` applies routes to the existing XML Navigation graph:
  - `Loading` → `SessionGateFragment` loading state.
  - `Unauthenticated` → root `loginFragment`.
  - Authenticated Owner/Captain with membership → root role-aware landing.
  - Authenticated without profile → business setup placeholder (completed in `CL-012`).
  - Authenticated unassigned profile → profile-only destination.
- Root transitions clear the entire back stack so back navigation cannot re-enter a stale authenticated screen after logout; rotation on sub-destinations is preserved because matching destinations are not re-navigated.

### Screens and logout safety

- `LoginFragment` + `LoginViewModel`: validated email/password form, password visibility toggle, inline field errors cleared on edit, screen-level invalid-credential/network errors, disabled inputs/buttons + progress during submission, duplicate-submit guard, rotation-safe state, links to Owner/Captain signup, and a placeholder-build backend notice.
- `SignupFragment` + `SignupViewModel`: one validated form for Owner setup (full name, email, password, business name, currency) and Captain join (invite code) seeded from the shell destinations; loading, inline/screen errors, duplicate-submit guard, check-email state, and rotation-safe state.
- `ProfileFragment` + `ProfileViewModel`: authenticated identity/role summary, unassigned notice, logout action, and explicit pending-change warning using `ConfirmationDialog`. Logout with dirty local rows requires confirmation and confirms through `FakeCatchLogStore`/repository tests that data is preserved; logout works offline and returns to root auth.
- `PendingChangesDao`/`RoomPendingChangesRepository` count any row with `sync_state != 'CLEAN'` across all seven synchronized local tables. This adds a DAO query only; Room schema version 1 and the exported schema are unchanged.
- App wiring uses `CatchLogApplication` + `AppGraphProvider`/`AppContainer` factory so instrumentation tests can inject deterministic fakes without editing Activities/Fragments.

## Tests and verification

JVM tests added (53 total unit tests passed):

- `AuthValidatorTest` — login/registration/profile/password field rules.
- `AuthCacheMapperTest` — PostgREST timestamp/role/field mapping.
- `SupabaseAuthRepositoryTest` — validation-before-network, login caching, invalid credentials, Owner registration RPC normalization, confirmation-required outcome, Captain invite failure cleanup, cached offline session restore, logout preserving local rows, local profile pending update.
- `SessionRouteResolverTest` — loading/auth/Owner/Captain/membership setup/unassigned routing.
- `LoginViewModelTest`, `SignupViewModelTest`, `ProfileViewModelTest` — inline errors, error clearing, screen errors, fake signup success, pending-logout warning and confirmation.
- `AuthErrorMapperTest` — safe error mapping and sync error categories.

Commands executed with JDK 17:

```bash
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon --offline :app:testDebugUnitTest
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon --offline :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

All passed. Updated instrumented tests (`MainActivityTest`, `AuthFlowTest`, `AppShellTest`, `SampleFormTest`) compile into the androidTest APK. Connected execution could not be completed reliably in this environment (emulator process was lost during the server restart); these tests should be run with a booted emulator/device and, for real Supabase checks, manual network/token-refresh verification against the development project.

PostgreSQL verification for the new migration:

```text
MIGRATIONS_OK
has_owner_id = t
```

## Out of scope / follow-up

- `CL-012`: real Owner business setup / Captain invite join screen completion, invite generation UI, and membership cache integration.
- `CL-013`: profile-edit/password-change screens over the existing repository methods.
- `CL-014`: secured Edge Function and real `deleteAccount` implementation.
- Production email-confirmation handling is shown as a state; the deployed Auth setting for production remains a `CL-032` hardening checklist item.
- No passwords/tokens are written to logs or documents; `local.properties` remains untracked.
