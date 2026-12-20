# CL-024 — Trip Financial Summary Implementation Record

| Item | Value |
|---|---|
| Issue | `CL-024` — Calculate and display the trip financial estimate (`#18`) |
| Owner | Role A — LebgaaAbderrahmane |
| Status | Data/domain slice implemented on feature branch; issue remains open for XML screen integration |
| Contract baseline | `docs/16_MVP_CONTRACT.md` |
| Branch | `feature/CL-024-financial-summary` |

## Dependency / interface-first exception

`CL-021`–`CL-023` (Role B entry workflows/screens) are still open. This slice implements the core financial calculations and Room aggregation against the existing Room entry tables and schema, and tests them using direct Room fixtures. It does not require the Role B entry UI/repositories to be complete.

The XML summary section needs a trip detail screen (`CL-018`) to host it. That read-only display integration remains open in `CL-024` once `CL-018` exists.

## Delivered

### Pure domain calculation

- `domain/finance/TripFinancialCalculator.kt`
  - `TripFinancialAggregates` value object (catch count/grams, expense count/minor units, sale count/revenue minor units).
  - `fromEntries(tripId, currencyCode, entries)`:
    - filters out tombstoned (`deletedAt != null`) catches/expenses/sales;
    - sums integer grams and integer minor units using checked `Math.addExact`;
    - returns `TripFinancialSummary` with exact counts and totals.
  - `fromAggregates(...)` sums revenue minus operating cost using `Math.subtractExact`.
  - Negative results, zero entries, expenses-only, and sales-only cases are valid.
  - Overflow fails with a clear `ArithmeticException` message such as `"Total revenue overflow"`, `"Total operating cost overflow"`, or `"Total catch weight overflow"`.
- Currency is supplied as the business's fixed currency code; no conversion or floating-point arithmetic is used.

### Room aggregates and report repository

- `data/local/query/Aggregates.kt`
  - `CatchAggregate`, `ExpenseAggregate`, `SaleAggregate` result rows for SQL aggregates.
- `data/local/dao/Daos.kt`
  - `CatchEntryDao.observeAggregate(tripId)` — `COUNT(*)` + `SUM(weight_grams)` excluding tombstones.
  - `ExpenseDao.observeAggregate(tripId)` — `COUNT(*)` + `SUM(amount_minor)` excluding tombstones.
  - `SaleDao.observeAggregate(tripId)` — `COUNT(*)` + `SUM(total_amount_minor)` excluding tombstones.
  - Separate per-table aggregate queries avoid join multiplication of child rows.
- `data/repository/RoomReportRepository.kt` implements `ReportRepository`:
  - `observeTripSummary(tripId)` combines active trip + three aggregates + current business currency; returns a zero summary for empty/missing/inaccessible trips (no data leak), and updates from Room flows when entries change;
  - `getTripReportSnapshot(tripId)` authorizes the active membership, loads the active trip, active entries, vessel name, and business currency inside a transaction, and returns the snapshot with computed summary;
  - unauthorized/other-Captain/inaccessible trip → `NotFound`; unauthenticated → `AuthenticationRequired`; unexpected failures map to `Unexpected`.

## Verification

### JVM unit tests

- `TripFinancialCalculatorTest` — **5 tests, 0 failures**:
  - zero-entry summary with currency;
  - mixed entries with exact sums and tombstone exclusion;
  - expenses-only negative result and sales-only positive result;
  - `fromAggregates` counts/totals/result;
  - overflow boundaries for revenue, cost, and catch weight.
- Existing tests continue to pass: `FakeRepositoriesTest` (4), `VesselValidatorTest` (3), `TripRulesTest` (6).
- Total JVM tests: **18 tests, 0 failures**.

### Room instrumented tests on `emulator-5554` (API 37)

`RoomReportRepositoryTest` — **3 tests started/finished, 0 failures**:

1. `summaryAggregatesMultipleEntriesExcludeTombstonesAndUpdateReactively` — multiple catches/expenses/sales, deleted rows excluded, other trip entries excluded, exact totals, and continuous Flow update after mutations via a collector.
2. `summaryHandlesEmptyExpensesOnlyAndSalesOnlyStates` — zero, negative, and positive summary states with revenue/cost exactness.
3. `snapshotContainsActiveEntriesVesselAndSummaryAndRespectsRoleScope` — snapshot contains active entries, vessel name, and summary; Owner and assigned Captain succeed; other Captain, other business, and unauthenticated calls return contract errors or zero summaries without leaking child totals.

### Build gates

- `:app:testDebugUnitTest` — passed (18 tests).
- `:app:assembleDebug` — passed.
- `:app:lintDebug` — passed.
- `:app:assembleDebugAndroidTest` — passed.
- Targeted connected `RoomReportRepositoryTest` — 3 tests, 0 failures.
- GitHub CI is pending the PR run.

## Remaining work in CL-024

- Add the read-only XML trip financial summary section to the trip detail screen once `CL-018` exists (use `TripFinancialSummary` from the repository; label currency, estimates, grams; keep clearly read-only on Draft/Active/Submitted).
- Role B reviews readability/accessibility and uses `ReportRepository.getTripReportSnapshot` for CSV export (`CL-025`).

## Scope boundary

- No schema/migration changes were required; existing `catch_entries`, `expenses`, and `sales` tables supply the aggregates.
- No entry CRUD/screens, Supabase sync, crew shares, taxes, advanced analytics, charts, multi-currency, or accounting claims.
