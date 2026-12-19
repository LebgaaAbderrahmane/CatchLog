# Supabase Functions

## `delete-account` (planned)

This function is required because deleting a Supabase Auth user is an admin operation and the Android app must never contain the service-role key.

Implementation requirements:

- Verify the caller's normal user JWT.
- Derive the caller ID server-side; never accept an arbitrary target ID.
- Apply Owner versus Captain retention behavior from `docs/05_SECURITY.md`.
- Store privileged credentials only in Supabase function secrets.
- Avoid logging tokens, invite codes, personal profiles, or financial payloads.
- Return explicit success/failure and handle partial failures honestly.
- Test anonymous calls, invalid tokens, Owner deletion, Captain deletion, and repeated/failed deletion.

Deployment belongs to its backlog issue and must not occur against production during university development.
