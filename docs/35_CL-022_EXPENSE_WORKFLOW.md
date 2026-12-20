# CL-022 — Offline Expense-Entry Workflow

| Item | Value |
|---|---|
| Issue | `CL-022` — Implement the offline expense-entry workflow (`#16`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-022-expense-workflow` |
| Dependencies | `CL-018`, `CL-020` |

## Delivered

- Added exact two-decimal money parser/formatter helpers (`FormParsers.parseMoneyToMinorUnits`/`formatMinorForInput`) rejecting excess fractional digits, signs, malformed input, and overflow without binary floats or silent rounding.
- Extended the shared entry list/editor with Expense type:
  - `EntryListViewModel` displays expenses with stable category key, exact business-currency amount (`CATEGORY · 45.50 DZD`), UTC incurred time, optional note, and Flow-backed updates.
  - `EntryEditorViewModel`/editor supports category (`FUEL`/`BAIT`/`ICE`/`OTHER`), exact amount in fixed `DZD`/business currency, required UTC incurred date, optional note (max 300), inline `REQUIRED`/`INVALID_FORMAT`/`OUT_OF_RANGE` errors, rotation-safe input, progress/duplicate guards, and one-time Saved/Deleted events.
  - Delete confirmation uses repository tombstone; Owner/Submitted/other-Captain read-only and isolation behavior through `TripEntryRepository`.
- Added Expenses entry button on trip detail with live count, plus layouts/strings and contract field mappings.
- Added unit tests (`EntryViewModelsTest` expense cases, `FormParsersTest` money parsing) and `ExpenseWorkflowTest` instrumentation coverage.

## Verification

- `:app:testDebugUnitTest` passed: money boundary parsing (`12`, `12.50`, `12.345`, `0`, negative, malformed, overflow), validation mappings, category/date/note handling, PENDING sync metadata, list formatting/currency, edit/delete/tombstone, Owner/Submitted read-only, other-Captain isolation.
- `:app:compileDebugAndroidTestKotlin` passed with captain validation/rotation/create/edit/delete and Owner/Submitted read-only tests.

## Out of scope

Receipt photos, taxes, multi-currency conversion, crew-share deductions, recurring expenses, payments, and post-submission edits.
