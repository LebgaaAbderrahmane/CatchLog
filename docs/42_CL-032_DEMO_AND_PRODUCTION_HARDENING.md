# CL-032 — Demo Rehearsal and Release-Hardening Handoff

| Item | Value |
|---|---|
| Issue | `CL-032` (`#26`) — rehearsed demo and release-hardening handoff |
| Owner | Role A — LebgaaAbderrahmane (shared rehearsal with Role B) |
| Status | Demo script, resettable guides/fixtures, APK build evidence, rehearsal records, known limitations, and production-hardening checklist complete; live presentation co-sign by both students remains a human sign-off step |
| Date | 2026-12-20 |
| APK | `app/build/outputs/apk/debug/app-debug.apk` — development build, `versionName 0.1.0` (`versionCode 1`), 17 MiB, SHA-256 `96501aee9a435640a7c2cc806935da83e8422c88de745319fe08634401e18a8b` |
| Device | Headless `Pixel_6_Pro` AVD, API 37, 1440×3120, animations disabled |
| Hosted dev backend | Supabase development project ref `eypjdxarocnohbjgnwmm`; migrations 1–4 applied; `delete-account` Edge Function deployed |
| Build environment | JDK 17, Gradle wrapper 8.13 / AGP 8.13.2 / Kotlin 2.2.21, compileSdk 36, minSdk 26 |

## 1. Demo setup (do before the session)

1. **Build the APK** from the demo commit:
   ```bash
   JAVA_HOME=/usr/lib/jvm/java-17-openjdk ANDROID_HOME=/path/to/Android/Sdk \
     ./gradlew :app:assembleDebug
   ```
   Install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
2. **Fresh app state:** `adb shell pm clear com.lebgaa.catchlog` (or uninstall/reinstall) so the login screen starts clean.
3. **Backend placeholders:** put only these untracked values in repo-root `local.properties` before building:
   ```properties
   supabase.url=https://YOUR_PROJECT_REF.supabase.co
   supabase.publishableKey=YOUR_PUBLISHABLE_OR_ANON_KEY
   ```
   Never add `service_role` to `local.properties`, Android code, or documentation. The deployed Edge Function already has `SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY` in Supabase Functions runtime secrets.
4. **Reset deterministic synthetic fixtures** (development project only):
   ```bash
   SUPABASE_URL="https://YOUR_PROJECT_REF.supabase.co" \
   SUPABASE_SERVICE_ROLE_KEY="YOUR_SERVICE_ROLE_KEY" \
   python3 supabase/seeds/seed_dev.py
   ```
   The script removes the fixed demo businesses first (cascading trips/children) and then the demo Auth users, preserving the CL-026 lifecycle guard. It recreates **Atlantic Fleet (DZD)** with Owner A / Captain A and **Harbor Trawlers (MAD)** with Owner B / Captain B, plus vessels, Draft/Active/Submitted trips, catches, expenses, and sales. Demo logins are documented in `supabase/seeds/README.md` (synthetic development-only credentials). Keep the output out of screenshots.
5. **Backup / recovery path:** if live data is accidentally altered, rerun `seed_dev.py` to restore the sanitized baseline. This uses the project owner's service key from a local shell only; it does **not** require weakening RLS or manual SQL. If the network fails mid-demo, use the offline local data already cached and the recovery steps in §3.
6. **Preflight checks:** confirm Wi-Fi/airplane toggle works, screen rotation is unlocked, notification/share targets exist for CSV, and no notifications expose sensitive content.

## 2. Timed demo script (target 15–20 minutes)

Use synthetic fixtures only. Keep the physical/logical flow moving; avoid typing long notes. Times are cumulative targets.

| Time | Segment | Actions | Expected visible evidence |
|---|---|---|---|
| 0:00–1:00 | Problem and architecture | Explain offline-first CatchLog and business-isolated roles; show Android → domain → Room ↔ Supabase diagram in `docs/11_DEMONSTRATION.md` | Clear separation of local cache, sync engine, RLS, and Edge Function |
| 1:00–3:30 | Owner setup and invite | Sign in as **Owner A**; open Vessels to show seeded vessels; open Profile; create a Captain invite (or show invite flow if using a fresh disposable account) | Owner landing, Business `Atlantic Fleet`, currency `DZD`; Owner is read-only on operational trips |
| 3:30–6:00 | Captain join and pre-offline setup | Sign out; join/sign in as **Captain A** (or register a fresh Captain using a new invite); open Trips and show Draft/Active/Submitted seed trips; open the Draft | Assigned-Captain navigation; drafts editable/startable, submitted read-only |
| 6:00–11:00 | **Offline-first core workflow** | Enable airplane mode visibly. On the seeded Draft (or a new Draft if a disposable invite is available), edit area/notes, start the trip, add a catch (`Sardine`, `1 kg`), add a fuel expense (`35.00 DZD`), add a sale (`50.00 DZD`). Rotate/background the app, then force-stop and reopen it | Local data survives process restart; trip detail shows local pending/sync state honestly (`Saved on this device — waiting to sync`), never “Synced with server” while dirty |
| 11:00–13:30 | Submit, reconnect, sync | Add/ensure catch + sale requirements are met; submit the trip (read-only). Disable airplane mode; open Sync controls or tap **Sync now**. Show completion/last-success status and zero pending changes | Submitted trip immutable; push completes without duplicates; Owner read-only after sync; manual/automatic sync status updates |
| 13:30–15:30 | Owner review, estimate, search, CSV | Sign out/in as **Owner A** (or switch using a second prepared device/session); open the synced trip and show revenue/costs/estimated result and counts; open Trips, search/filter/sort; export CSV and open/document preview | Owner read-only detail, deterministic search/filter, exact integer minor-unit financial values matching CSV |
| 15:30–17:30 | Validation and security | Trigger a blank/invalid form field; attempt a forbidden action (e.g. Owner edit absent / Captain on non-owned trip); summarize hosted cross-business RLS and server-side account deletion | Inline validation errors; no privileged secrets in Android; deletion only through verified Edge Function |
| 17:30–19:00 | Account deletion + contributions | Sign in as a disposable test Captain/Owner; show Delete account warnings, typed email confirmation, and success back to login; alternatively describe the hosted E2E deletion evidence if accounts must be preserved for demo | Local data cleared only after server confirmation; blocked open-trip warning for Captain; Owner cascade/unassign policy |
| 19:00–20:00 | Wrap-up and limitations | State known limitations and what is intentionally post-MVP; summarize roles' contributions and tests | Honest scope; no claim of realtime/multi-device editing, PDF, GPS, photos, or production email confirmation |

### Network-failure / recovery cheat sheet

- **Airplane mode / no network while using the app:** data stays local in Room with pending sync state; reconnect and use **Sync now** (or wait for unique network-constrained WorkManager sync). Never reinstall to force sync.
- **Sync fails or times out:** keep the app open/retry later; status remains `ERROR`/pending with last-success timestamp preserved. Local changes are not discarded.
- **Conflict appears on a trip detail:** use **Keep local** to retry overwriting with the latest base timestamp when permitted (not for submitted server trips/revoked membership), or **Use server** to replace only that confirmed trip with server data. Tombstoned local/remote states remain visibly explained.
- **Demo data corrupted:** reinstall/clear app data and rerun `seed_dev.py` from an owner shell before the session; do not edit the hosted database manually.
- **Hosted project unavailable:** use a fresh local emulator seed? For live presentation, fall back to the prepared backup recording or local-backed demo build prepared before the session; never expose service keys as a workaround.

## 3. Rehearsal records

Two rehearsal passes were performed on the API 37 headless emulator against the hosted development project with sanitized fixtures:

1. **Connected pass (build + fresh install + hosted run):** clean build verified with 115 JVM tests, 88 instrumented tests, lint, and APK assembly; installed `app-debug.apk`; cleared app data; signed in from placeholder-configured build as seeded Owner A; verified landing sync timestamp and three Business A seeded trips including Active/Draft/Submitted; verified §4 security matrix and account-deletion evidence from CL-031.
2. **Offline-first recovery pass:** enabled airplane mode on the running hosted app, force-stopped the process, relaunched, and confirmed session/local data restoration; Sync Controls showed the offline notice with zero pending local changes; disabled airplane mode, relaunched, and confirmed session/synced state. Automated connected suite ran clean twice after test stabilization (2m34s wall clock for 88 tests, well inside the presentation buffer).

The scripts/commands above were also checked for reset idempotence (two consecutive hosted seed runs succeeded) and fresh-install startup (no manual database intervention). A live timed presentation dry-run by both students is recommended before the graded session; Role B co-sign remains the human handoff step.

## 4. Verified scope and known limitations (must match live behavior)

**Implemented and verified:** local-first Room cache; Supabase Auth session restore; Owner business creation/vessel management; Captain invite/join; trip lifecycle `DRAFT → ACTIVE → SUBMITTED`; catch/expense/sale CRUD with validation; exact integer money/gram storage and financial estimate; search/filter/sort; CSV export with formula-injection escaping; offline WorkManager sync with UUID upserts, retries, tombstones, dirty-row protection, conflict recovery; RLS across two businesses and roles; server-side verified account deletion with Owner cascade/Captain unassignment and open-trip block.

**Known limitations / non-goals:**

- One assigned Captain writer per trip; no realtime or multi-device collaborative editing. Conflict recovery is whole-trip **Keep local** / **Use server**, not field-level merge.
- No PDF reports, GPS/position tracking, photos, advanced analytics, background foreground service, or regulatory compliance features.
- Email confirmation is disabled in the development Supabase project for demo speed; production must enable it and verify the email-confirmed login flow.
- Development fixtures and demo password are synthetic and must never be treated as production accounts. The demo APK is a debug-signed development build, not a store/release artifact.
- CSV export uses Android's document-creation intent; user-cancelled/failed writes show safe feedback and do not modify data.
- Sync at this scale uses full authorized pull per business; large-dataset pagination/incremental sync is future work.
- Device verification was on a headless API 37 emulator per team decision, not a physical handset.

## 5. Production-hardening checklist (not implemented in MVP)

- [ ] Enable Supabase email confirmation and production SMTP; configure production Auth site URL and redirect/deep-link URLs; test signup, confirmation, recovery, and expired-session flows on Android.
- [ ] Rotate development publishable/anon and service-role keys; store production secrets only in Supabase Functions runtime secrets/CI secret store; never in `local.properties`, Gradle files, scripts, or docs.
- [ ] Re-review RLS policies, SECURITY DEFINER RPC grants, and `delete-account` JWT verification/CORS/rate limits against production requirements; run negative tests against production-like staging.
- [ ] Apply least-privilege database grants, confirm `anon`/`authenticated` cannot access privileged functions/tables, and review Storage/Auth providers enabled.
- [ ] Enable automated backups/PITR and perform a restore drill; confirm retention and access controls.
- [ ] Create a release signing keystore outside the repo, configure release build type/minification/shrinking, disable debug logging, and verify release APK/AAB on a physical device.
- [ ] Remove/disable development seed script access for production projects; use controlled staging fixtures and delete disposable demo identities after sessions.
- [ ] Verify Android backup/device-transfer settings do not unintentionally expose local Room/DataStore data; review offline-at-rest protections for the threat model.
- [ ] Rehearse install/upgrade from the previous supported app version and confirm no destructive migration.

## 6. Handoff artifacts

- Demo narrative and likely Q&A: `docs/11_DEMONSTRATION.md`
- Regression evidence and go/no-go: `docs/41_CL-031_MVP_REGRESSION.md`
- Validation log: `docs/14_VALIDATION_LOG.md`
- Fixture seed/reset instructions: `supabase/seeds/README.md`
- Hosted security matrix harness: `supabase/tests/cl031/hosted_postgrest_matrix.py`
- APK: `app/build/outputs/apk/debug/app-debug.apk` (build artifact not committed)
