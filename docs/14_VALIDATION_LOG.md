# Validation Log

Use this log for release-relevant evidence. Each entry should link to an issue/PR and use synthetic data. Do not attach secrets, real customer exports, access tokens, or invitation codes.

## Environment record

| Field | Value |
|---|---|
| Validation date | Pending |
| Commit/PR | Pending |
| Android Studio | Pending |
| Gradle / AGP / Kotlin | 8.13 / 8.13.2 / 2.2.21 |
| JDK | 17 |
| compileSdk / minSdk | 36 / 26 |
| Device or emulator | Pending |
| Supabase migration version | Pending |

## Automated checks

| Check | Result | Evidence / report path | Tester |
|---|---|---|---|
| `:app:assembleDebug` | Pending | Pending | Pending |
| `:app:testDebugUnitTest` | Pending | Pending | Pending |
| `:app:lintDebug` | Pending | Pending | Pending |
| `:app:connectedDebugAndroidTest` | Pending | Pending | Pending |
| Supabase migration from clean DB | Pending | Pending | Pending |
| RLS anonymous/cross-business suite | Pending | Pending | Pending |

## Manual acceptance scenarios

| Scenario | Result | Evidence/issue | Tester |
|---|---|---|---|
| Owner registration/business/vessel/invite | Pending | Pending | Pending |
| Captain registration with invite | Pending | Pending | Pending |
| Full trip CRUD and state transitions | Pending | Pending | Pending |
| Catch/expense/sale validation | Pending | Pending | Pending |
| Search/filter/sort | Pending | Pending | Pending |
| Offline create/edit/process restart | Pending | Pending | Pending |
| Manual/background sync without duplicates | Pending | Pending | Pending |
| Owner read-only review | Pending | Pending | Pending |
| Financial positive/zero/negative results | Pending | Pending | Pending |
| CSV export and escaping | Pending | Pending | Pending |
| Profile/password/logout | Pending | Pending | Pending |
| Owner and Captain account deletion | Pending | Pending | Pending |
| Accessibility/layout checks | Pending | Pending | Pending |

## Known limitations at sign-off

| Limitation | Accepted reason | Future issue or risk |
|---|---|---|
| Pending | Pending | Pending |

## Final sign-off

- Student 1 / selected role: pending.
- Student 2 / selected role: pending.
- Date and demonstration commit: pending.

Sign only when the evidence exists. An unchecked item is not implicitly passed.
