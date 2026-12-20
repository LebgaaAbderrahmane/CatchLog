# CL-012 — Owner Business Setup and Captain Invite/Join

| Item | Value |
|---|---|
| Issue | `CL-012` — Create an Owner business and join a Captain by invite code (`#6`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests, lint, debug APK, androidTest APK, and PostgreSQL membership/RLS verification passed |
| Branch | `feature/CL-012-membership-invite` |
| Dependencies | `CL-008`, `CL-011` |

## Delivered

### Membership repository/cache and provider

- `AuthMembershipProvider` implements the shared `MembershipProvider` from `AuthRepository.observeSession()` and `observeProfile()`. It emits an `ActiveMembership` only for an authenticated session whose cached profile matches the user id and has a business/role; otherwise `null`. This supplies local repositories with server-derived membership rather than caller ids.
- `SupabaseBusinessRepository` implements `BusinessRepository`:
  - `observeBusiness()` combines authenticated session + cached profile and observes the cached Room business by the profile's `businessId`, emitting `null` when signed out/unassigned.
  - `createCaptainInvite()` requires an authenticated Owner profile, delegates to `InviteGateway`, and rejects a response whose business id differs from the cached membership.
- `SupabaseInviteGateway` calls the `create_captain_invite` RPC through PostgREST, maps the response to `CaptainInvite` with UTC epoch `expiresAt`/`usedAt`, maps errors through the safe `AuthErrorMapper`, and never logs invite codes. `UnconfiguredInviteGateway` returns `NetworkRequired` for the placeholder build.
- App graph now provides `businessRepository` and `membershipProvider` alongside `authRepository`/`pendingChangesRepository`.

### Owner setup and invite UI

- `BusinessSetupFragment` replaces the shell placeholder for authenticated users without membership; it offers Owner setup and Captain join routes and a sign-out action.
- `SupabaseAuthRepository.registerOwner`/`registerCaptain` support an authenticated user without a profile by using the existing session JWT for the RPC instead of creating a second Auth user. New unauthenticated signups still create the Auth session then call the RPC transactionally; confirmation-required signups keep the check-email state.
- `OwnerInviteFragment` + `OwnerInviteViewModel`:
  - Reachable from an Owner-only `Invite a Captain` button on the Owner landing (hidden for Captains).
  - Displays cached business name/currency and generates a single-use 24-hour invite code.
  - Shows the code in selectable text with UTC expiry, copy-to-clipboard using a labeled `ClipData`, and plain-text `ACTION_SEND` share chooser.
  - Shows a clear offline/network error while preserving any previously generated code; permission errors map to an Owner-only message; no invite code or sensitive data is logged.
- Captain join uses the validated `SignupFragment` invite-code mode from `CL-011`: invalid/expired/used/duplicate codes produce a generic field error with no membership; valid codes create `CAPTAIN` membership and route to Captain landing; the cached business/role survives app restart.

### Server-side membership behavior verified

Using the ordered `CL-009`/`CL-011` migrations on a clean PostgreSQL 17 instance with Supabase-style `auth.uid()`, `anon`, and `authenticated` fixtures:

- Owner A/B registration created exactly one business + `OWNER` profile each; duplicate Owner registration failed (`23505`) with no second row.
- Invalid Owner input failed (`22023`) and rolled back completely (zero profile/business rows for that fixture).
- Owner invite creation returned a code bound to the caller's business; Owner B could not select Business A's invite; Captain could select zero invites.
- Anonymous role could not execute membership RPCs; authenticated caller with no `uid` claim failed with `authentication_required` (`28000`).
- Invalid, expired, and already-used invite codes failed with the same generic `invalid_invite` (`22023`) error and created no profile.
- Valid invite joined Captain A to Business A and set `used_at`/`used_by`; a second join attempt failed `already_registered` (`23505`) and left the new invite unused.
- Second fixture set joined Captain B to Business B; Captain A saw only Business A/profile and Owner A saw only Business A. Captain A could not create invites (`42501`).
- Direct `INSERT` into `profiles`/`captain_invites` and direct `UPDATE profiles.role`/`businesses` were denied (`42501`); business currency update was rejected as immutable (`23514`).
- Final fixture counts: 2 businesses, 4 profiles.

## Tests and verification

JVM tests added (62 total unit tests passed):

- `SupabaseBusinessRepositoryTest` — Owner invite success + cached business observation, Captain/unauthenticated denial, mismatched-business guard, offline error propagation and signed-out hidden business.
- `AuthMembershipProviderTest` — derived membership, signed-out/unassigned/mismatched profile behavior.
- `OwnerInviteViewModelTest` — business summary, generated invite, offline error preserving previous code.
- `SupabaseAuthRepositoryTest` — added authenticated-no-profile setup recovery test (no second signup call).
- `CL-011` auth/session tests remain green.

Commands executed with JDK 17:

```bash
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon --offline :app:testDebugUnitTest
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon --offline :app:assembleDebug :app:assembleDebugAndroidTest
JAVA_HOME=/tmp/opencode/jdk17 ./gradlew --no-daemon --offline :app:lintDebug
```

All passed. Instrumented tests updated/added:

- `OwnerInviteTest` — Owner generates/copies invite, offline error preserves code, Captain landing hides invite action.
- `AuthFlowTest` — added Captain invalid invite error + valid join routing, invite form rotation; existing Owner signup/logout/pending-warning/restoration tests.
- Existing `AppShellTest`, `SampleFormTest`, `MainActivityTest` use the updated test container and navigation ids.

Connected instrumentation was executed on an API 35 emulator: **36 tests completed, 0 failures** after fixing ambiguous toolbar/content title matchers and the configured-build launcher assertion. The linked Supabase project was also tested end-to-end via Auth/PostgREST with synthetic Owner, Captain, and invalid-invite fixtures, including RLS isolation and cleanup verification (zero leftover fixture users/businesses).

## Out of scope / follow-up

- Full operational table RLS policies/grants and two-business PostgREST matrix remain `CL-026`.
- Invite list/history, invite emails/push, QR codes, multiple businesses, role switching, ownership transfer, and member lists remain out of MVP scope.
- Hosted Supabase project `db push`/manual Auth verification requires untracked project credentials; the local PostgreSQL verification above validates SQL behavior without claiming hosted deployment.
