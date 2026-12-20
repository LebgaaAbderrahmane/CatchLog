# CL-025 — Complete Trip Report CSV Export

| Item | Value |
|---|---|
| Issue | `CL-025` — Export a complete trip report as CSV (`#19`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-025-csv-export` |
| Dependencies | `CL-020`, `CL-024` |

## Delivered

- `report/TripCsvExporter` deterministic UTF-8 CSV serializer:
  - Stable 37-column header with explicit `record_type`/`section` columns.
  - Rows: `TRIP` metadata/vessel/Captain snapshot, sorted `CATCH`, `EXPENSE`, `SALE` records, aggregated `EXPENSE_TOTAL` by category, `SALE_TOTAL` by species, and `SUMMARY` with exact revenue/costs/estimated result/counts/weight.
  - CRLF line endings, ISO-8601 UTC timestamps, exact two-decimal money + currency code, kg formatting up to three decimals, stable UUIDs.
  - RFC-style escaping for commas/quotes/CR/LF/Unicode, plus spreadsheet formula mitigation (leading `=`, `+`, `-`, `@` text prefixed with apostrophe) without corrupting numeric negatives.
- `report/ReportCsvWriter` writes UTF-8 bytes to SAF output streams on IO and returns false for missing/failing streams; cancellation is rethrown.
- Trip detail now includes **Export CSV** action visible for Owner and assigned Captain (including empty and Submitted trips):
  - Loads a read-only report snapshot from `ReportRepository`, serializes CSV, launches `ACTION_CREATE_DOCUMENT` (`text/csv`) with filename `catchlog-<tripReference>.csv`.
  - Handles picker cancellation without false success, writes on IO, shows progress/error/success messages, and never mutates trip/sync data.
  - Pending CSV is retained in ViewModel across picker/rotation and cleared after write/cancel.
- Added unit tests (`TripCsvExporterTest`, export flow in `TripViewModelsTest`) and instrumentation (`TripExportTest`).

## Verification

- `:app:testDebugUnitTest` passed: deterministic repeat/golden CSV, parser round-trip with quotes/commas/newlines/Unicode, formula-prefix safety, empty trip vs full trip, negative estimated result, aggregate totals, writer success/null/failing stream, and read-only export flow with unchanged sync metadata.
- `:app:compileDebugAndroidTestKotlin` passed including Owner/Submitted export action visibility tests.

## Out of scope

PDF, charts, batch/business-wide export, cloud upload, email/share automation, broad storage permissions, and regulatory report formats.
