# CL-023 — Offline Sale-Entry Workflow

| Item | Value |
|---|---|
| Issue | `CL-023` — Implement the offline sale-entry workflow (`#17`) |
| Owner | Role B — Moumennjr |
| Status | Implemented; JVM tests and androidTest compilation passed |
| Branch | `feature/CL-023-sale-workflow` |
| Dependencies | `CL-018`, `CL-020` |

## Delivered

- Extended the shared entry list/editor with Sale type:
  - `EntryListViewModel` displays sales with species, exact business-currency total (`Mackerel · 150.50 DZD`), integer-gram weight formatted in kg, UTC sold time, and optional buyer/notes-free details.
  - `EntryEditorViewModel`/editor supports required species (1–80), positive integer grams, required exact two-decimal total amount, required UTC sold time, optional buyer name (max 80); inline field errors for blank/malformed/range values; rotation-safe state; progress/disable/duplicate guards; one-time Saved/Deleted events.
  - Sale total is entered directly (not derived from catches); amounts stay integer minor units and weights integer grams; delete uses repository tombstone; Owner/Submitted/other-Captain read-only and isolation paths enforced through `TripEntryRepository`.
- Added Sales button with live count on trip detail, sale layouts/strings, and `EntryType.SALE` navigation.
- Added unit tests (sale validation/list/format/CRUD/read-only/isolation) and `SaleWorkflowTest` instrumentation coverage.

## Verification

- `:app:testDebugUnitTest` passed including sale ViewModel cases and existing money/date/trip tests.
- `:app:compileDebugAndroidTestKotlin` passed with captain validation/rotation/create/edit/delete and Owner/Submitted read-only tests.

## Out of scope

Marketplace, payment collection/status, invoices, customer accounts, automatic catch-stock reconciliation, multi-currency pricing, per-unit analytics, and post-submission edits.

## Update — Fish species dropdown (PR #64)

- Sale species is now a locked dropdown filtered to species already logged as catches on the trip (English/French catch names canonicalized and deduplicated).
- With no catches, the field is disabled with “Log a catch first to select a species”; if catches exist but none match the catalog, a separate unavailable helper is shown.
- Existing sales with stored species outside the catalog are still displayed; their contract/validation is unchanged so other fields can be edited without silently rewriting the stored species.
- See [Fish Species Dropdown](47_FISH_SPECIES_DROPDOWN.md) for behavior and verification.
