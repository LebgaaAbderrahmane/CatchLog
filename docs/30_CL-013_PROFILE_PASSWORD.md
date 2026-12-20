# CL-013 — Profile Edit and Password Change

| Item | Value |
|---|---|
| Issue | `CL-013` — Edit profile details and change account password (`#7`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-013-profile-password` |
| Dependencies | `CL-010`, `CL-011` |

## Delivered

- Extended `AuthGateway`/`SupabaseAuthGateway` with a safe server-first profile update (`PATCH profiles` by authenticated user id, RLS/column grants permit only `full_name`/`phone`) and kept existing Supabase password-change reauthentication flow.
- `SupabaseAuthRepository.updateProfile` now updates the server first and writes the returned server profile into Room as `CLEAN` (with server timestamps); offline/failure leaves cache and form input unchanged. `FakeAuthRepository` mirrors online-only behavior and clean cache updates.
- Profile hub now shows authenticated email (read-only), full name, role, and cached business name/currency, with navigation to:
  - **Edit profile**: validated full name/optional phone form, inline field errors cleared on edit, progress/duplicate-submit guard, success/error feedback, rotation-safe state, and server-confirmed cache consistency.
  - **Change password**: current/new/confirm password form with 8–72 character rules, mismatch validation, password visibility toggles, progress/duplicate-submit guard, success clears password fields, wrong-current/offline/expired-session mappings, and no password/token logging or storage.
- Added navigation routes, strings, validation mismatch mapping, and unit/instrumented tests.

## Verification

- JVM unit tests passed (including `ProfileEditAndPasswordViewModelTest` and updated `SupabaseAuthRepositoryTest` server-first/error cases).
- `:app:compileDebugAndroidTestKotlin` passed with new `ProfileAccountTest` covering edit validation/rotation/cache update, password mismatch/success, and offline password preservation.
- Existing auth/logout/pending-change tests remain green.

## Out of scope

Email change, avatar/upload, password reset email, role/business editing, and account deletion (`CL-014`).
