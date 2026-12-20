# CL-014 — Secured Account Deletion Edge Function and Android Confirmation

| Item | Value |
|---|---|
| Issue | `CL-014` — Delete an account through a secured Supabase Edge Function (`#8`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Edge Function, SQL cleanup compatibility, Android gateway/cleaner/UI, and tests implemented; hosted deployment requires project owner `supabase functions deploy` credentials |
| Branch | batched with CL-028/CL-029/CL-020/CL-024 follow-up PR |
| Dependencies | `CL-011`, `CL-012` |

## Server side

- `supabase/functions/delete-account/index.ts`:
  - Verifies `Authorization: Bearer <user JWT>` server-side with the Supabase Admin client (`auth.getUser(token)`); user id is derived only from the verified JWT, never accepted from the body.
  - Rejects missing/invalid token (401), non-POST methods (405), and restricts CORS to optional `ALLOWED_ORIGIN` (no wildcard; native Android needs no browser CORS).
  - Reads caller's profile role via service client; for a Captain counts assigned trips with status `DRAFT`/`ACTIVE` and returns generic `409 open_trips_exist` without deleting anything. (Per CL-026/contract, `captainId` may become null only for submitted history; tombstoned Draft rows still count as `DRAFT` and must not bypass the guard.)
  - Deletes the Auth user through `auth.admin.deleteUser(userId)` using the server-only `SUPABASE_SERVICE_ROLE_KEY`; GoTrue's delete transaction runs FK cascades:
    - Owner: `businesses.owner_id` cascade removes business/vessels/trips/children/invites; `unassign_profiles_on_business_delete` sets remaining Captains' `business_id`/`role` null while preserving their Auth accounts.
    - Captain with no DRAFT/ACTIVE trips: `profiles.id` cascade removes profile; `trips.captain_id ON DELETE SET NULL` clears Submitted history while CL-026 `enforce_trip_invariants` allows that change only on `SUBMITTED` and preserves `captain_name_snapshot`.
  - Returns only safe error codes (`authentication_required`, `open_trips_exist`, `account_deletion_failed`, `server_not_configured`, `method_not_allowed`); never logs/returns tokens, emails, or service keys.
- `supabase/functions/delete-account/logic.ts` + `logic_test.ts` — pure bearer parsing and authorization decision, Deno-tested (3 tests).
- No new migration needed: CL-026 FK cascades/triggers already implement Owner cascade, Captain submitted-history preservation, open-trip block, and unassignment.
- Deployment (project-owner shell; never commit secrets):

```bash
npx supabase@latest functions deploy delete-account --project-ref YOUR_PROJECT_REF
```

`SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY` are provided by the Supabase Functions runtime as function secrets/environment; set optional `ALLOWED_ORIGIN` only if a browser client is intended. Hosted function deployment/invocation still requires the project owner's CLI login/access token, which is not present in this workspace.

## Android side

- `data/account/AccountDeletionGateway.kt`: `SupabaseAccountDeletionGateway` invokes `POST $SUPABASE_URL/functions/v1/delete-account` with the current Supabase session access token + public `apikey`; maps 2xx → success, 401 → `AuthenticationRequired`, 403/409 → `PermissionDenied`, transport errors → `NetworkRequired`, else `Unexpected`; no response payload/token logging. `UnconfiguredAccountDeletionGateway` returns `NetworkRequired` for placeholder builds.
- `SupabaseAuthRepository.deleteAccount`:
  - requires authenticated session and typed `confirmationEmail` matching the signed-in email (case-insensitive, trimmed);
  - invokes the gateway first; server failure returns the safe `AppError` and leaves local cache/session untouched;
  - on confirmed server deletion, clears only this account's local data via `AccountDataCleaner`, best-effort local sign-out, clears in-memory profile/session, and returns success.
- `data/account/AccountDataCleaner.kt`: `RoomAccountDataCleaner` cancels that account's unique sync work, clears all Room tables in one transaction, and clears UI-only `lastSuccessfulSyncAt`.
- `ui/profile/DeleteAccountFragment` + `DeleteAccountViewModel` + `fragment_delete_account.xml`:
  - reachable from Profile **Delete account**;
  - role-specific business/account impact warning (Owner business deletion + Captain access removal; Captain open-trip block/history; unassigned), pending-sync warning, offline notice, signed-in email;
  - online-only destructive button disabled offline; requires typed account email before calling repository; duplicate-submit guard/progress; inline mismatch/required errors; safe blocked/offline/network/failure messages; passwords/tokens never shown;
  - on success session flow clears the back stack to root login (MainActivity route), and local cache is cleared.

## Verification

- JVM: `DeleteAccountViewModelTest` (owner typed confirmation/clear, Captain open-trip block, offline guard), `SupabaseAuthRepositoryDeleteTest` (confirmed deletion clears local/session; mismatched email and server failure leave everything intact). Total JVM suite: **115 tests, 0 failures**.
- Instrumented API 37 emulator: `AccountDeletionUiTest` 3/3 (Owner warning/pending confirmation/errors/success back to root login; Captain empty-trip block preserving session/data; offline disabled state) and `RoomAccountDataCleanerTest` 1/1 (all local tables/status cleared, account work cancelled).
- SQL: local PostgreSQL 17 full migration chain + CL-026 account lifecycle fixture (`CL026_ACCOUNT_LIFECYCLE_OK`): Owner deletion cascades business data and unassigns Captains; submitted Captain deletion clears `captain_id` preserving snapshot; nondeleted open-trip Captain deletion blocked.
- Deno: `deno test supabase/functions/delete-account/logic_test.ts` (3 passed) and `deno check supabase/functions/delete-account/index.ts` passed.

## Residual boundary

The Edge Function has not been deployed to the hosted Supabase project from this workspace because no Supabase CLI access token/service-role secret is available to the agent; run the deploy command above (and optionally test with a disposable account) before final demo. Local cleanup failure during UI deletion is caught so the session still clears; normal Room transactions are verified by `RoomAccountDataCleanerTest`.
