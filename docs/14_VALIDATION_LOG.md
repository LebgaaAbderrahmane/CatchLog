# Validation Log

Use this log for release-relevant evidence. Each entry links to an issue/PR and uses synthetic data. Do not attach secrets, real customer exports, access tokens, or invitation codes.

## Environment record

| Field | Value |
|---|---|
| Validation date | 2026-12-20 |
| Commit/PR | Harbor Ledger UI redesign branch on top of `be0a8dc` (PR #61) |
| Android Studio / CLI | Gradle wrapper 8.13; AGP 8.13.2; Kotlin 2.2.21 |
| JDK | 17 (`/usr/lib/jvm/java-17-openjdk`) |
| compileSdk / minSdk | 36 / 26 |
| Device or emulator | Headless `Pixel_6_Pro` AVD, API 37, 1440×3120, animations disabled |
| Supabase migrations | 4/4 applied locally from clean PostgreSQL 17 and remote-matched on hosted dev project `eypjdxarocnohbjgnwmm` |
| Edge Function | `delete-account` deployed on dev project; Deno logic tests 3/3 + type check passed |
| APK | `app/build/outputs/apk/debug/app-debug.apk`, 17 MiB, SHA-256 `96501aee9a435640a7c2cc806935da83e8422c88de745319fe08634401e18a8b` |

## Automated checks

| Check | Result | Evidence / report path | Tester |
|---|---|---|---|
| `:app:assembleDebug` / `:app:assembleDebugAndroidTest` | Pass | Gradle build output | Role A |
| `:app:testDebugUnitTest` | **124 tests, 0 failures** (includes HomeViewModel + form restoration tests) | `app/build/test-results/testDebugUnitTest/` | Role A |
| `:app:lintDebug` | Pass | `app/build/reports/lint-results-debug.html` | Role A |
| `:app:connectedDebugAndroidTest` (API 37 AVD) | **96 tests, 0 failures, 0 skipped** (includes Harbor Ledger navigation/home/filter/picker tests) | `app/build/reports/androidTests/connected/debug/index.html` | Role A |
| Supabase migration from clean PostgreSQL 17 | Pass | `docs/41_CL-031_MVP_REGRESSION.md` §1 | Role A |
| RLS anonymous/cross-business SQL matrix | `CL026_OPERATIONAL_RLS_MATRIX_OK` | `supabase/tests/cl026/20_rls_matrix.sql` | Role A |
| Account lifecycle SQL | `CL026_ACCOUNT_LIFECYCLE_OK` | `supabase/tests/cl026/30_account_lifecycle.sql` | Role A |
| Real PostgREST HTTP/JWT matrix (local) | `CL026_POSTGREST_MATRIX_OK` | `supabase/tests/cl026/40_postgrest_matrix.py` | Role A |
| Hosted development RLS/role matrix | **18/18 passed** | `supabase/tests/cl031/hosted_postgrest_matrix.py` | Role A |
| Hosted account deletion E2E (both role policies) | **10 checks passed** | `docs/39_CL-014_ACCOUNT_DELETION.md`, `docs/41_CL-031_MVP_REGRESSION.md` §4 | Role A |
| Demo fixture reset idempotence (hosted, two runs) | Pass | `supabase/seeds/seed_dev.py` / `seed_dev.py` README | Role A |

## Manual / rehearsal scenarios

| Scenario | Result | Evidence/issue | Tester |
|---|---|---|---|
| Owner registration/business/vessel/invite | Verified (automated + hosted seed login) | `AuthFlowTest`, `OwnerInviteTest`, `CL-031` §2–3 | Role A |
| Captain registration with invite | Verified (automated + hosted SQL/matrix) | `AuthFlowTest`, `CL-026` SQL, hosted matrix | Role A |
| Full trip CRUD and state transitions | Pass (automated) | `TripCrudTest`, `RoomTripRepositoryTest`, hosted submitted-immutability check | Role A |
| Catch/expense/sale validation | Pass (automated) | `CatchWorkflowTest`, `ExpenseWorkflowTest`, `SaleWorkflowTest` | Role A |
| Search/filter/sort | Pass (automated) | `TripSearchFilterTest` | Role A |
| Offline create/edit/process restart | Pass (automated + hosted rehearsal) | `TripCrudTest`, `RoomSyncRepositoryTest`, `CL-031` §3 | Role A |
| Manual/background sync without duplicates | Pass (automated) | `RoomSyncRepositoryTest`, `SyncWorkerTest`, `SyncWorkSchedulerTest` | Role A |
| Owner read-only review | Pass (automated + hosted matrix) | `TripCrudTest`, hosted matrix | Role A |
| Financial positive/zero/negative results | Pass (automated) | `TripFinancialCalculatorTest`, `RoomReportRepositoryTest` | Role A |
| CSV export and escaping | Pass (automated) | CSV unit tests, `TripExportTest` | Role A |
| Profile/password/logout | Pass (automated) | `ProfileAccountTest`, auth repository tests | Role A |
| Owner and Captain account deletion | Pass (automated + hosted E2E) | `AccountDeletionUiTest`, `RoomAccountDataCleanerTest`, hosted 10-check E2E | Role A |
| Accessibility/layout checks | Pass (CL-030) | `docs/43_CL-030_UI_POLISH_ACCESSIBILITY.md`: focus/keyboard Espresso tests, TalkBack tree spot check, font-scale 1.3 and 1080×1920 spot checks, WCAG contrast ratios, lint | Role A |
| Timed live presentation rehearsal | Rehearsal artifacts ready; live co-sign pending | `docs/42_CL-032_DEMO_AND_PRODUCTION_HARDENING.md` | Role A (Role B co-sign) |

## Known limitations at sign-off

| Limitation | Accepted reason | Future issue or risk |
|---|---|---|
| One Captain writer; no realtime multi-device editing | MVP scope | Conflict recovery is whole-trip Keep local / Use server only |
| Email confirmation disabled in development project | Demo speed | Production checklist requires enabling and testing verified-email flow |
| Development seed credentials and debug APK | Academic MVP/demo artifact | Never deploy dev fixtures or service keys to production; production hardening checklist in `docs/42_CL-032_DEMO_AND_PRODUCTION_HARDENING.md` |
| Headless emulator used, no physical handset run | Team decision for this cycle | Repeat smoke on physical device if hardware available |
| Full authorized pull per business, no pagination | Dataset scale | Incremental/paginated sync post-MVP |

## Final sign-off

- Student 1 / selected role: pending final role-owner acknowledgement (evidence above).
- Student 2 / selected role: pending co-sign.
- Date and demonstration commit: 2026-12-20 build on top of `d101756`; update commit/PR link when merged.

Sign only when the evidence exists. An unchecked item is not implicitly passed.

## PR #64 fish species dropdown follow-up verification (2026-12-22)

| Field | Value |
|---|---|
| Branch | `feat/fish-species-dropdown`, based on `65014f0` (PR #64 + follow-up fixes local) |
| Environment | JDK 17; compileSdk 36 / minSdk 26; Pixel_6_Pro AVD API 37 (1440×3120, `-gpu swangle`, animations off, Gboard disabled for the API 37 dialog-focus quirk) |
| APK | `app/build/outputs/apk/debug/app-debug.apk`, 17 MiB, SHA-256 `129c7be55f15368674fd7f6617e98b3c2065fe59a84bb10b1c7b38250df8d592` |
| Physical device | Redmi `21121119SC` (`selene`), Android 11 / API 30, serial `f5cc454f0512`; `adb install -r` success and MainActivity cold launch `Status: ok` |

| Check | Result |
|---|---|
| `:app:testDebugUnitTest` | **131 tests, 0 failures** (adds catalog, icon mapping, and sale-availability/draft restoration tests) |
| `:app:connectedDebugAndroidTest` (API 37 AVD) | **98 tests, 0 failures, 0 skipped** (adds dropdown workflow and helper-state coverage) |
| `:app:lintDebug` | 0 errors; 149 remaining warnings; 0 `IconLocation` after moving icons to `drawable-nodpi` |
| `:app:assembleDebug`, `:app:assembleDebugAndroidTest` | Pass |
| Asset provenance | 28 WebP icons resized to 192 px max and documented as missing source/license in `docs/licenses/FishSpeciesIcons-NOTICE.md`; dev/demo only until confirmed |
