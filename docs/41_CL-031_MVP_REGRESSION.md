# CL-031 — End-to-End MVP, Offline, and Security Regression

| Item | Value |
|---|---|
| Issue | `CL-031` (`#25`) — consolidated regression and go/no-go |
| Owner | Role A — LebgaaAbderrahmane (data/sync/RLS evidence; shared Android journey evidence) |
| Status | **PASS (GO for CL-032)** on the development build and hosted development project |
| Date | 2026-12-20 |
| Branch | Batched `CL-031` + `CL-032` PR on top of PR #59 (`d101756`) |
| Device/API | Headless `Pixel_6_Pro` AVD, API 37, 1440×3120, animations disabled |
| Toolchain | JDK 17, Gradle wrapper 8.13, AGP 8.13.2, Kotlin 2.2.21, compileSdk 36 / minSdk 26 |
| Hosted dev project | Project ref `eypjdxarocnohbjgnwmm`; all four migrations remote-matched via `supabase migration list`; `delete-account` Edge Function deployed by project owner |
| APK | `app/build/outputs/apk/debug/app-debug.apk` (development debug build, 17 MiB, SHA-256 `96501aee9a435640a7c2cc806935da83e8422c88de745319fe08634401e18a8b`) |

No credentials, tokens, service keys, or real customer data are stored in this record. Hosted checks used only the seeded synthetic demo identities or disposable test identities deleted at the end of the check.

## 1. Automated and database evidence

| Suite / check | Command or harness | Result |
|---|---|---|
| JVM unit tests | `./gradlew :app:testDebugUnitTest` | **115 tests, 0 failures** |
| Instrumented Android tests | `./gradlew :app:connectedDebugAndroidTest` | **88 tests, 0 failures, 0 skipped** |
| Lint | `./gradlew :app:lintDebug` | Task passed |
| Debug APK + test APK build | `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest` | Passed |
| Fresh PostgreSQL 17 migration chain + RLS SQL matrix | `supabase/tests/cl026/00_setup.sql`, all `migrations/*.sql`, `10_fixtures.sql`, `20_rls_matrix.sql` | `CL026_OPERATIONAL_RLS_MATRIX_OK` |
| Account lifecycle SQL | `30_account_lifecycle.sql` | `CL026_ACCOUNT_LIFECYCLE_OK` |
| Real PostgREST HTTP/JWT matrix | local PostgREST v12.2.3 + `40_postgrest_matrix.py` | `CL026_POSTGREST_MATRIX_OK (all HTTP/JWT assertions passed)` |
| Hosted development RLS/role matrix | `supabase/tests/cl031/hosted_postgrest_matrix.py` | **18/18 checks passed** (`HOSTED_CL031_RLS_MATRIX_OK`) |
| Hosted account-deletion policy E2E | Disposable Owner/Captain pairs through deployed `delete-account` function | **10/10 checks passed** (see §4) |
| Deno function logic/tests | `deno test supabase/functions/delete-account/logic_test.ts`, `deno check .../index.ts` | **3 tests passed**, type check passed |
| Demo fixture reset idempotence | `supabase/seeds/seed_dev.py` run twice consecutively against hosted project | Both runs succeeded with identical fixture counts |

### Regression fixes delivered in this batch

The 13 previously failing Role B connected UI tests now pass without changing production behavior:

- Replaced ambiguous `Draft`/`Submitted` status-text clicks with unique trip-reference list-item clicks (`CatchWorkflowTest`, `ExpenseWorkflowTest`, `SaleWorkflowTest`, `TripCrudTest`, `TripExportTest`).
- Added `UiWaits.kt` polling helpers for Flow/Room-backed UI updates and popup-window selection via `inRoot(isPlatformPopup())` for Exposed dropdowns.
- Corrected `TripCrudTest` to derive the server-generated trip reference after creation and to expect the trip-list empty state (`trip_empty_title`/message) after draft deletion.
- Corrected `TripSearchFilterTest` asynchronous waits/assertions and `TripExportTest` scroll-to-export and detail navigation.
- Isolated `MainActivityTest` from persisted device state by installing the fake test container before launching the real `MainActivity` route. This also makes the test deterministic after a manual hosted-app session exists on the emulator.

## 2. Role × business × network regression matrix

| Area | Owner A / Business A | Captain A / Business A | Owner B / Captain B / Business B | Unassigned / anonymous | Evidence |
|---|---|---|---|---|---|
| Auth, business bootstrap, invite join | Register/sign in, business/vessel management; hosted seed login | Invite join/sign in, assigned trips | Fully isolated second business; cross-business reads return empty | Anonymous denied; unassigned sees no operational rows and cannot insert | JVM auth tests, `AuthFlowTest`, `OwnerInviteTest`, hosted 18-check matrix |
| Vessels / trips / entries CRUD | Read-only operational trips; manages vessels | Assigned-Captain writer only; lifecycle `DRAFT → ACTIVE → SUBMITTED`; draft tombstone | Captain B cannot mutate A; Owner B cannot mutate A vessels/trips | Direct inserts denied (`401`/`403`); profiles hidden | `TripCrudTest`, `VesselCrudTest`, `CatchWorkflowTest`, `ExpenseWorkflowTest`, `SaleWorkflowTest`, `RoomTripRepositoryTest`, `RoomTripEntryRepositoryTest` |
| Single-writer / submitted freeze | Owner edit denied | Non-assigned captain denied; submitted edit rejected (`submitted_trip_immutable`) | Business isolation verified | n/a | CL-026 trigger/RLS SQL + PostgREST + hosted matrix |
| Offline create/edit/restart | Local Room works offline; session survives process restart | Trip/entry forms survive rotation; pending state stays local | Same client behavior, isolated data namespace | Offline login/actions fail safely | `TripCrudTest`, workflow tests, `CatchLogDatabaseTest`, `RoomSyncRepositoryTest`, hosted offline-host rehearsal |
| Sync push/pull/idempotence | Parent-before-child push, full authorized pull, dirty preservation | Staged submission pushes only after dependencies; retry repeats no duplicates | Only own-business rows pulled/pushed | Push auth failure stops retries | `RoomSyncRepositoryTest` (all 14 sync scenarios), `SyncWorkerTest`, `SyncWorkSchedulerTest` |
| Conflict recovery | n/a | Whole-trip Keep local / Use server; remote submitted/revoked membership blocks Keep local | Isolated remote mutations cannot cross businesses | n/a | `RoomSyncRepositoryTest` conflict/retry tests, `TripConflictRecoveryViewModelTest`, `TripConflictUiTest` |
| Financial estimate + CSV | Same persisted snapshot and values | Entry costs/sales aggregate by integer minor units/grams | Business currency (`MAD`) formatting; A uses `DZD` | n/a | `TripFinancialCalculatorTest`, `RoomReportRepositoryTest`, CSV/export tests, `TripExportTest` |
| Account lifecycle | Owner delete cascades business/vessels/trips/children; Captains unassigned but Auth preserved | Captain with open DRAFT/ACTIVE blocked (`409`); submitted history preserved with snapshot and `captain_id = null` | Unassigned Captain deletion succeeds | Unassigned disposable account deleted via function | `AccountDeletionUiTest`, `RoomAccountDataCleanerTest`, `SupabaseAuthRepositoryDeleteTest`, `DeleteAccountViewModelTest`, hosted E2E, SQL lifecycle test |

## 3. Offline and hosted rehearsal evidence

Per the team decision, device testing used the headless API 37 emulator rather than a physical phone.

1. **Fresh install/connected smoke on hosted dev project:** installed `app-debug.apk`, cleared app data, launched, signed in as seeded synthetic Owner A against the hosted project. Landing showed `Synced · 2026-12-20 16:14 UTC`; Trips showed the three seeded Business A trips (`TR-20261219-A00002` Active, `TR-20261218-A00001` Draft, `TR-20261215-A00003` Submitted).
2. **Offline continuity / process restart:** enabled airplane mode, force-stopped and relaunched the app; persisted session restored the Owner landing. Sync Controls displayed the offline notice and remained on the local database with zero pending changes. Disabled airplane mode and relaunched; session and synced state remained intact.
3. **Hosted fixture reset:** after fixing `seed_dev.py` to delete fixed demo businesses (cascading trips/children) before deleting demo Auth users, fixture reset succeeded twice. This preserves the CL-026 guard that rejects deleting a Captain Auth user while assigned DRAFT/ACTIVE trips exist; no policy was bypassed.
4. **No secret/personal data in logs or docs:** hosted scripts read untracked `local.properties`/CLI keys in memory, redact keys, print only pass/fail markers, and never print JWTs or service keys. Android logs contain safe error codes/messages only; synthetic fixture credential is explicitly development-only in `supabase/seeds/README.md`.

## 4. Account deletion hosted policy verification

Executed against the deployed `delete-account` Edge Function on the development project with disposable synthetic accounts:

- Unauthenticated function request rejected (`401`).
- Captain with a DRAFT trip blocked (`409 open_trips_exist`); Auth profile/account and trip data preserved.
- Owner deletion succeeded; business/vessels/trips removed by cascade and assigned Captain remained authenticated with `role = null`, `business_id = null`.
- Unassigned Captain deletion succeeded.
- Captain with submitted history deletion succeeded; trip stayed `SUBMITTED` with `captain_id = null` and preserved `captain_name_snapshot`; catch history preserved.
- Cleanup deletion of second Owner succeeded; all temporary accounts removed.

## 5. Defect triage and residual limitations

| Item | Classification | Disposition |
|---|---|---|
| 13 connected UI test failures inherited from prior UI PRs | Test-only defects (ambiguous matchers, async waits, stale expectations) | Fixed and full 88-test suite passes |
| `seed_dev.py` failed to reset fixtures when demo Captains had open trips | Demo tooling defect; correctly exposed by lifecycle guard | Fixed reset order and verified twice on hosted project |
| Email confirmation disabled on development Supabase project | Accepted development-only setting | Production checklist in CL-032 requires enabling and testing verified-email flow |
| Single-writer conflict extension / multi-device collaborative editing | Out of MVP scope | Documented limitation; whole-trip recovery remains available |
| Headless emulator only (no physical phone run) | Accepted team decision for this cycle | All device evidence recorded on API 37 AVD; run physical-device smoke if hardware becomes available |
| Hosted deployment/rotation requires project-owner Supabase CLI access | Operational boundary | Deployed for dev project by owner; production checklist keeps secrets with project owner |

## 6. Go / No-Go recommendation

**GO for CL-032 demo and handoff.** All automated suites are green (115 JVM, 88 instrumented, SQL/PostgREST matrices, Deno function checks), hosted cross-business/unauthorized write checks pass, offline/process-restart continuity is verified, and both role account-deletion policies are verified end-to-end on the deployed development function. Remaining items are explicitly classified development-only settings or post-MVP hardening covered in the CL-032 checklist.
