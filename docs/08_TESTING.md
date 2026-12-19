# Testing and Validation

Testing uses synthetic businesses, users, vessels, and trips. No production customer data is needed for the academic MVP.

## 1. Test levels and ownership

| Level | Main coverage | Primary owner | Shared responsibility |
|---|---|---|---|
| JVM unit tests | Financial calculations, validation, state transitions, query options, CSV escaping | Role A for calculations; Role B for form/CSV behavior | Review boundary cases |
| Room tests | CRUD, relations, tombstones, filtered queries, dirty-flag transactions, migrations | Role A | Role B supplies realistic UI scenarios |
| Sync tests | Push order, retry idempotence, full-pull merge, dirty-row protection, permanent failures | Role A | Role B tests visible sync states |
| Supabase/RLS tests | Registration, invite consumption, table policies, cross-business denial, deletion function | Shared | Both must understand security failures |
| UI/instrumented tests | Auth/navigation, form errors, list/detail, document-creation intent, accessibility basics | Role B | Role A verifies data displayed correctly |
| Manual system tests | Offline-to-online workflow, process death, rotation, account lifecycle | Shared | Both sign the final checklist |

A feature is not complete when only its happy-path UI works.

## 2. Required JVM test groups

### Financial calculator

- No entries produces zero totals for an unsubmitted Draft.
- Multiple sales and expenses use exact minor-unit sums.
- Positive, zero, and negative estimated results.
- Integer-boundary/range validation before conversion.
- Tombstoned entries are excluded.
- Formatting is locale-independent in CSV and uses the business currency in UI.

### Trip rules

- Every allowed and forbidden state transition.
- Submission with missing vessel, catch, sale, or departure.
- Captain/Owner edit permissions at the domain-contract level.
- Submitted records cannot be edited or deleted.
- Search text trimming and deterministic sorting ties.

### Validation and CSV

- Empty species/name, non-positive weight/amount, excessive input length, invalid dates.
- Decimal input with correct gram/minor-unit conversion and no binary-float artifacts.
- CSV commas, quotes, newlines, Unicode, empty values, and formula-leading text.

## 3. Room and sync tests

1. Create/read/update/delete a trip and restore it after database reopen.
2. Draft deletion leaves a tombstone; list queries exclude it.
3. Captain and business constraints prevent accidental local cross-account reads.
4. Dirty metadata and the business update commit or roll back together.
5. Repeating the same UUID upsert produces one remote/local record.
6. Push handles parent-before-child ordering and child-before-parent deletion rules.
7. Full pull applies clean remote changes but never overwrites a dirty local row.
8. Repeating the same complete pull remains idempotent, including identical timestamps and tombstones.
9. Network failure retains pending work; exponential retry does not create duplicate workers.
10. Permanent authorization failure stops retry loops and produces an actionable state.
11. Whole-trip **Keep local** retries only with current permission/status and the latest base remote timestamp; **Use server** affects only the confirmed trip, while remote submission/revoked membership disables Keep local.

## 4. Supabase security validation

Create at least:

- Business A with Owner A and Captain A.
- Business B with Owner B and Captain B.
- One anonymous/unassigned test identity.

Verify:

- A cannot read or mutate B's profiles, vessels, trips, catches, expenses, sales, or invites.
- Captain A cannot modify Owner A, vessels, another Captain's trips, role, or business membership.
- Owner A cannot edit operational trips despite reading them.
- Invites expire and cannot be reused, including concurrent registration attempts.
- Every table rejects anonymous access.
- Account deletion targets only the verified caller and follows Owner/Captain data policy.

Record test date, migration version, tester, result, and evidence issue link. Do not paste access tokens into evidence.

## 5. Core manual scenarios

### M-01: Complete connected workflow

Register Owner, create business/vessel, invite Captain, register Captain, create a trip, add entries, submit, sync, review as Owner, and export CSV.

### M-02: Offline continuity

After prior login, enable airplane mode; create/edit a trip and entries; rotate the device; force-stop and reopen; verify data; disable airplane mode; manually sync; confirm exactly one remote copy.

### M-03: Validation and errors

Exercise blank required fields, invalid decimals/dates, duplicate actions, offline login, bad invite, expired session, cancelled CSV document selection, failing document writes, and sync authorization failure.

### M-04: Account lifecycle

Edit profile, change password, log in with the new password, log out offline, and delete both test account types after confirmation. Verify local and remote results.

### M-05: Roles and navigation

Verify Owner and Captain see only permitted actions, direct attempts are rejected, back behavior preserves forms, and Submitted records are read-only.

### M-06: Accessibility and layout

Test small/large screens, font scaling, portrait layout, keyboard navigation where supported, labels, 48dp targets, contrast, and errors not based only on color.

## 6. Performance checks

Performance testing is deliberately modest:

- Seed 200 trips with representative entries and verify list/search responsiveness.
- Measure cold start on a mid-range emulator/device without making unsupported hardware claims.
- Confirm no database/network work runs on the main thread.
- Check repeated sync clears eligible dirty flags and does not duplicate data or leave unnecessary repeated pending writes.

## 7. Final readiness checklist

- [ ] Clean checkout builds using the wrapper and documented JDK/SDK.
- [ ] Unit, Room, and instrumented suites planned for MVP pass.
- [ ] All high-priority issues have linked test evidence.
- [ ] RLS negative tests pass for every table.
- [ ] Airplane-mode/process-restart demonstration passes twice consecutively.
- [ ] Full account lifecycle passes for Owner and Captain.
- [ ] Search/filter/sort and all CRUD operations are demonstrated.
- [ ] No secrets, sensitive logs, or real customer exports enter Git.
- [ ] Documentation matches actual behavior and known limitations.
- [ ] Final demo works with synthetic data and a rehearsed fallback.

## 8. Evidence and contribution records

Each pull request names the tests executed and their result. Each team member maintains a short issue/PR contribution list. Screenshots use synthetic data; failed tests and unresolved limitations are reported honestly rather than hidden from the final documentation.
