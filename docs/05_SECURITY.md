# Security and Privacy

Security is an MVP requirement, not post-MVP polish. CatchLog uses Supabase Auth and Postgres Row Level Security; Android role checks improve usability but never replace backend enforcement.

## 1. Identity and session

- Email/password authentication is delegated to Supabase Auth.
- Passwords are never stored in Room, DataStore, logs, analytics, or documentation.
- The app does not implement its own password hashing or token protocol.
- Supabase session persistence is handled through the SDK. The app does not create a second custom access-token store.
- First-time login and registration require connectivity. Previously authenticated users can perform assigned local work offline until logout or remote session invalidation is detected.
- Logout always clears the active UI/session route, including when offline. Pending records remain associated with their original account and are never exposed to a different business/account.

For a production release, device-lock guidance, secure session-storage review, local database encryption, and session revocation behavior require an additional threat-model review.

## 2. Business membership and invitations

- Owner registration creates one business through a trusted Postgres registration function.
- Captain registration requires a valid, single-use, unexpired invitation code.
- Invitation generation is restricted to the Owner of that business.
- Codes have high entropy, an expiry, `used_at`, and `used_by`; they are not sequential numbers.
- Registration consumes the invite atomically so two accounts cannot use it concurrently.
- Users cannot edit their own `role` or `business_id` through PostgREST profile updates.
- The development Supabase project may disable email confirmation for demonstration speed. Production must enable and handle confirmation rather than silently keeping development settings.

## 3. Row Level Security

Every exposed table follows this default-deny process:

1. Enable RLS.
2. Add no broad `USING (true)` policies.
3. Derive identity from `auth.uid()`, not client-supplied user IDs.
4. Derive business membership and role from the authenticated Profile.
5. Check parent Trip ownership for child-entry writes.
6. Revoke unnecessary table/column privileges.
7. Test anonymous, Owner, Captain, same-business, cross-business, and unassigned-profile cases.

Service-role access bypasses RLS and therefore must never be included in Android, screenshots, Git history, CI logs, or issue descriptions.

## 4. Safe account deletion

Android cannot safely contain the Supabase admin credentials needed to delete an Auth user. Account deletion therefore uses a server-side Edge Function:

1. Android sends the caller's normal user access token.
2. The function verifies that token and derives the user ID server-side.
3. It does not accept an arbitrary target user ID.
4. For a Captain, it applies the documented trip-history/anonymization policy and deletes that Auth user.
5. For an Owner, it deletes the owned business data, unassigns other Captains, and deletes only the Owner's Auth account.
6. The app handles success/failure without claiming deletion before server confirmation. Local account data is cleared according to the same policy.

The function requires reauthentication for destructive use and a confirmation phrase in the UI. Privileged function logs must not contain access tokens or sensitive record bodies.

## 5. Secret management

| Value | Android allowed? | Storage |
|---|---:|---|
| Supabase project URL | Yes | Untracked `local.properties`/CI environment |
| Publishable/anon key | Yes, with RLS | Untracked `local.properties`/CI environment |
| Service-role key | **Never** | Supabase function secrets only |
| User password | Never persist | Auth request only |
| Access/refresh token | SDK-managed only | No custom logs/files |
| Captain invite code | Display only when needed | No logs or committed screenshots |

`local.properties`, `.env`, generated keystores, and production exports are ignored by Git. Example files contain placeholders only.

## 6. Data protection

- Transport uses HTTPS through Supabase.
- Room lives in app-private storage and all local queries include current business/ownership constraints.
- Root/jailbreak extraction and physical forensic attacks are outside the academic MVP's claims.
- No continuous GPS or precise fishing location is collected. General area is optional user-entered text.
- Logs include only non-sensitive IDs/categories needed for diagnosis and exclude credentials, full profiles, financial payloads, and invite codes.
- User-generated CSV text is sanitized against spreadsheet formula injection.

## 7. Authorization abuse cases to test

- Captain changes a request's `business_id` to another business.
- Captain updates an Owner profile or changes their own role.
- Captain edits another Captain's trip in the same business.
- Owner modifies trip data despite having read-only operational permission.
- Anonymous user reads a table by guessing a UUID.
- Used or expired invite is reused concurrently.
- Deleted account continues to use an old local cache or token.
- Client attempts to reopen a Submitted trip by direct PostgREST update.

Each test must fail safely at the backend, not merely produce an Android error message.

## 8. Privacy and legal boundaries

The MVP is not a regulatory fisheries logbook and does not claim legal compliance. Account retention/deletion behavior must be explained in the user interface and re-evaluated with real operators before a commercial launch. Production legal obligations vary by jurisdiction and are not inferred in this academic design.
