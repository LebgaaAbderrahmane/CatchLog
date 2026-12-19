# Data Model and Synchronization

## 1. Modeling rules

- UUIDs are generated before the first local save, so offline records never depend on a server-generated ID.
- Remote-synchronized deletions are soft deletes using `deleted_at`. They appear as deletions in the UI but remain as tombstones until a future retention policy removes them.
- `created_at` records creation; `updated_at` is the remote change timestamp used for pull synchronization. Server timestamps are authoritative after synchronization.
- Money is stored as signed 64-bit minor units—for example, cents—plus one business ISO currency code. The MVP never converts currencies.
- Catch and sale weights are stored as integer grams. UI input/output may display kilograms with up to three decimal places.
- Every remote row carries `business_id` for direct RLS checks, even when it could be inferred through a parent.

## 2. Logical entities

| Entity | Important fields | Ownership and purpose |
|---|---|---|
| Business | `id`, `owner_id`, `name`, `currency_code`, timestamps | Top-level data-isolation boundary. One Owner business in the MVP. |
| Profile | `id` matching Auth user, `business_id`, `role`, `full_name`, `phone`, timestamps | Owner/Captain application identity. Role/business changes use trusted functions only. |
| CaptainInvite | `id`, `business_id`, `code`, `expires_at`, `used_at`, `used_by`, timestamps | Single-use Owner-generated invitation. Only the registration function validates it for a new Captain. |
| Vessel | `id`, `business_id`, `name`, `registration_number`, `notes`, `deleted_at`, timestamps | Owner-managed boat selectable for trips. |
| Trip | `id`, `trip_reference`, `business_id`, `vessel_id`, `captain_id`, `captain_name_snapshot`, `status`, `departure_at`, `return_at`, `general_area`, `notes`, `deleted_at`, timestamps | Principal CRUD entity and single-writer boundary. The display reference is immutable and derived from departure date plus UUID characters, not a security identity. |
| CatchEntry | `id`, `business_id`, `trip_id`, `species`, `weight_grams`, `quality_grade`, `notes`, `deleted_at`, timestamps | Recorded catch by species. |
| Expense | `id`, `business_id`, `trip_id`, `category`, `amount_minor`, `note`, `incurred_at`, `deleted_at`, timestamps | FUEL, BAIT, ICE, or OTHER trip cost. |
| Sale | `id`, `business_id`, `trip_id`, `species`, `weight_grams`, `buyer_name`, `total_amount_minor`, `sold_at`, `deleted_at`, timestamps | Revenue record; total amount avoids unit-price rounding ambiguity. |

### Local-only metadata

Room additionally stores:

- Dirty/pending state on each synchronized record, updated in the same transaction as the business write.
- Last safe sync error category, without sensitive server payloads.
- Last successful sync time for UI display only.

There is no separate outbox table or incremental sync cursor in the MVP. A dirty record is the pending operation. Full-pull pagination, incremental cursors, and a durable generalized outbox are post-MVP scaling work.

## 3. Relationships and deletion behavior

- A Business has Profiles, Vessels, Trips, Invites, and all trip entries.
- A Trip belongs to one Vessel and one assigned Captain; entries belong to one Trip.
- `captain_name_snapshot` preserves readable historical reports if a Captain account is later deleted.
- Deleting an Owner's business deletes its operational data. Other Captain profiles become unassigned rather than having their Auth accounts deleted.
- Deleting a Captain account removes personal profile access but retains authorized business trip history with the Captain foreign key cleared and the snapshot retained.
- Draft deletion uses tombstones. Submitted records cannot be deleted through normal CRUD.

## 4. Trip state machine

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> ACTIVE: Start trip
    ACTIVE --> SUBMITTED: Submit complete trip
    DRAFT --> [*]: Soft delete
```

Rules:

1. Only the assigned Captain can transition their own trip.
2. Draft and Active trips are editable; Submitted trips are read-only.
3. Starting requires a valid active vessel and departure time.
4. Submission requires at least one catch and one sale, plus valid required fields.
5. There are no backward transitions or post-submission corrections in the MVP.
6. The backend repeats critical state/ownership checks; client validation is only a usability aid.

## 5. Financial calculations

For one trip, excluding tombstoned entries:

```text
revenue_minor      = sum(Sale.total_amount_minor)
operating_cost     = sum(Expense.amount_minor)
estimated_result   = revenue_minor - operating_cost
total_catch_grams  = sum(CatchEntry.weight_grams)
```

Optional display metrics must use the same integer inputs. A result is zero when values balance, not “missing.” A trip with no sales has zero recorded revenue and is not submittable. No labor, taxes, depreciation, or unpaid buyer balance is inferred.

Validation:

- Amounts must be positive at entry and are range-checked before integer conversion.
- Weight must be greater than zero.
- The app may warn if sold weight exceeds recorded catch weight for a species, but the MVP does not treat this as accounting-grade inventory validation.
- Formatting is performed only at the UI/export boundary.

## 6. Query model

Trip list queries are parameterized by:

- Current business and, for Captains, current Captain ID.
- Trimmed case-insensitive search text across trip reference/general area/notes and related vessel name. Species-level search is post-MVP.
- Required status and start/end departure-date filters; a vessel filter is optional convenience only.
- Newest/oldest departure or most-recently-updated sorting, with trip UUID as a deterministic tie-breaker. Financial-result sorting/filtering is post-MVP.
- `deleted_at IS NULL` in every visible query.

The initial MVP may compute financial projections for a moderate synthetic dataset in a local query. Pagination is added only if measured list performance requires it.

## 7. Synchronization protocol

### 7.1 Preconditions

Sync requires a valid authenticated session, an assigned business, network connectivity, and no account-deletion state. A Captain must not sync into a business different from the record's `business_id`.

### 7.2 Push order

1. Vessel inserts/updates/tombstones.
2. Trip inserts/updates.
3. Catch, Expense, and Sale inserts/updates.
4. Child tombstones, then eligible Draft-trip tombstones.
5. Record per-entity result and retain failures for retry.

The app uses idempotent upserts by UUID. It does not create a new UUID during retry. PostgREST responses are mapped back to Room and remote timestamps are saved.

### 7.3 Full-pull merge

1. Pull vessels, then trips, then child records visible to the authenticated Owner business or own-Captain scope.
2. Apply rows idempotently in dependency order. Receiving the same row again is normal and must not create a duplicate.
3. Never overwrite a dirty local row silently. Preserve the local edit and mark a sync conflict for diagnosis.
4. Apply clean remote changes and tombstones using remote timestamps/version metadata for comparison.
5. Save the last-success time for UI display only after the complete pull/merge succeeds. It never filters the next pull.

This deliberately uses a full authorized pull to reduce MVP complexity. It is suitable only for the small synthetic/pilot dataset. Full-pull pagination, incremental sync, and cursors are post-MVP optimizations.

### 7.4 Conflict policy

The single-writer rule prevents normal Owner/Captain edit conflicts. It does not make every anomaly impossible:

- Dirty local row + newer remote row: retain local, surface a whole-trip conflict for explicit resolution, and never silently discard either version.
- Clean local row + newer remote row: apply remote.
- Local Submitted + remote editable: retain Submitted and investigate; never reopen implicitly.
- Remote authorization failure: stop affected entity sync, keep local data, and require session/membership review.

When a conflict is detected, the user can resolve only at **whole-trip granularity**: **Keep local** retries the local trip version explicitly, while **Use server** discards local changes for that trip after a clear confirmation. Both choices preserve a conflict/audit status until completed. Field-level merge, a rich diff editor, and automatic last-write-wins are out of scope.

### 7.5 Retry behavior

Manual sync and WorkManager share one engine and a mutex/single-run guard. WorkManager uses a network constraint, exponential backoff, and unique work so repeated button taps cannot launch parallel workers. Permanent authorization/validation failures are not retried endlessly.

## 8. RLS access matrix

| Data | Owner | Captain |
|---|---|---|
| Own profile | Read/update allowed personal fields | Same |
| Business | Read own business; limited allowed settings | Read assigned business |
| Captain invite | Create/read own business invites | No management; trusted registration validation only |
| Vessel | CRUD own business | Read active assigned-business vessels |
| Trip | Read own business | CRUD own editable trips; submit own complete trips |
| Catch/Expense/Sale | Read own business | CRUD only through own editable parent trip |
| Other business data | No access | No access |

RLS is tested with at least two Owners and two Captains in different businesses. UI hiding is never treated as a security control.

## 9. CSV projection

The MVP CSV includes:

- Trip ID/reference, vessel, Captain snapshot, status, departure/return, and general-area text.
- Total catch kilograms, revenue, operating costs, estimated result, and currency.
- Aggregated expense totals by category and sale totals by species.

Fields are escaped according to CSV rules, including quotes, separators, newlines, and formula-leading characters. Spreadsheet formula injection is mitigated by prefixing dangerous untrusted text. Dates are ISO-8601 and numbers use locale-independent decimal formats.
