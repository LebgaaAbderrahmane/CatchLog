# Requirements and Acceptance Criteria

This document distinguishes mandatory MVP behavior from future ideas. Issue specifications provide implementation-level detail; this file is the acceptance baseline. Exact field names/types, repository signatures, and error types are canonical in [MVP Contract](16_MVP_CONTRACT.md).

## 1. Functional requirements

### 1.1 Identity and business membership

| ID | Requirement | MVP acceptance criteria |
|---|---|---|
| AUTH-01 | Register | Owner registration creates a business and profile. Captain registration requires a valid, unused, unexpired invite. Invalid input and invite errors are visible. |
| AUTH-02 | Login/logout | Valid credentials create a persistent session. Logout works even offline and returns to authentication. Invalid credentials do not reveal sensitive account details. |
| AUTH-03 | Profile | Users can view and edit their own display name and optional phone. Role and business membership are not editable through profile fields. |
| AUTH-04 | Password | Users can change their password through Supabase Auth, with validation and reauthentication when Supabase requires it. |
| AUTH-05 | Delete account | After explicit confirmation, the account is genuinely deleted through a server-side function. Local session/cache handling follows the deletion policy. No service-role key exists in Android. |
| BIZ-01 | Owner business | An Owner has exactly one business in the MVP and configures its name and one fixed two-decimal currency at registration. |
| BIZ-02 | Captain invite | An Owner can generate a single-use Captain invite and share its code outside the app. The invite identifies only the Captain role and expires automatically. |

### 1.2 Vessels

| ID | Requirement | MVP acceptance criteria |
|---|---|---|
| VES-01 | Manage vessels | Owners can add, list, view, edit, and delete vessels. Deletion is a synchronized soft delete, allowed only while no nondeleted trip references the vessel. |
| VES-02 | Validate vessels | A name is required and unique case-insensitively within the business among nondeleted vessels; registration number and notes are optional. A deleted vessel cannot be selected for a new trip. |
| VES-03 | Captain access | Captains can read active vessels in their business but cannot create or modify them. |

### 1.3 Trips

| ID | Requirement | MVP acceptance criteria |
|---|---|---|
| TRIP-01 | Create | Captains can create a Draft trip assigned to themselves with a same-business active vessel, departure time, optional return time, optional general-area text, optional notes, and a generated immutable `tripReference`. |
| TRIP-02 | Read | Captains see only their own assigned trips; Owners see all non-deleted trips in their business. Lists support empty, loading, offline, and error states. |
| TRIP-03 | Update | Only the assigned Captain can edit their Draft/Active trip metadata or entries. Submitted trips and entries are read-only for every role. |
| TRIP-04 | Delete | Only the assigned Captain can delete a Draft trip. Deletion tombstones the trip and all its nondeleted children in one transaction; it is never an unsynchronized local-only removal. |
| TRIP-05 | State transitions | Only the assigned Captain can move Draft to Active and Active to Submitted. Invalid transitions are rejected locally and remotely. |
| TRIP-06 | Single writer | One Captain owns a trip's edits. Owner review and simultaneous editing by multiple Captains/devices are not supported. |

### 1.4 Catch, expense, and sale entries

| ID | Requirement | MVP acceptance criteria |
|---|---|---|
| ENTRY-01 | Catch entries | Assigned Captains can add, edit, list, and delete catch entries on their own Draft/Active trips. Species and a positive integer-gram weight are required; there is no separate count field in the MVP. |
| ENTRY-02 | Expenses | Captains can record FUEL, BAIT, ICE, or OTHER expenses with a positive amount and optional note. |
| ENTRY-03 | Sales | Captains can record species, positive weight, total sale amount, optional buyer, and sale time. |
| ENTRY-04 | Submission validation | A trip can be submitted only with at least one catch, one sale, a departure time, and a valid vessel. Incomplete data is explained. |
| ENTRY-05 | Closed records | Entries cannot be changed after trip submission. Corrections after submission are explicitly post-MVP. |

### 1.5 Search, filtering, sorting, and financial summary

| ID | Requirement | MVP acceptance criteria |
|---|---|---|
| FIND-01 | Search | Trip reference, general-area text, notes, and vessel name can be searched with a trimmed, case-insensitive query. Species-level search is not required in the MVP trip search. |
| FIND-02 | Filter | Trips can be filtered by status and departure-date range. Filters can be combined with search and cleared. A vessel filter is an optional convenience only if the stable list contract already supports it. |
| FIND-03 | Sort | Trips can be sorted by newest/oldest departure or most recently updated. Sorting is stable when values tie. Financial-result sorting/filtering is post-MVP. |
| CALC-01 | Revenue | Revenue equals the sum of non-deleted sale total amounts for the trip. |
| CALC-02 | Costs | Operating cost equals the sum of non-deleted expenses. |
| CALC-03 | Result | Estimated result equals revenue minus operating costs, displayed with the business currency and a clear estimate label. |
| CALC-04 | Precision | Money uses minor-unit integers in one fixed two-decimal business currency and weight uses integer grams. No binary floating-point money calculations are allowed. |
| RPT-01 | CSV export | An exported CSV contains one trip header and its catch/expense/sale summaries. Android's `ACTION_CREATE_DOCUMENT` flow saves to a user-selected URI and handles cancellation and I/O errors without broad storage permissions. |

### 1.6 Offline behavior and synchronization

| ID | Requirement | MVP acceptance criteria |
|---|---|---|
| OFF-01 | Local-first writes | Saved changes appear immediately without internet and survive process death/restart. |
| OFF-02 | Offline session | A previously authenticated user can continue assigned offline work until logout or account/session invalidation. First-time login requires connectivity. |
| SYNC-01 | Manual sync | An authenticated online user can request sync and see in-progress, success-with-time, partial-failure, and offline states. |
| SYNC-02 | Background sync | WorkManager retries pending sync with network constraints and exponential backoff. It does not run continuous GPS or polling. |
| SYNC-03 | Idempotence | UUID upserts and tombstones ensure retrying the same operation does not create duplicate records. |
| SYNC-04 | Pull | The app retrieves the full remote dataset visible to the current business/Owner or own-Captain scope, acceptable only for small MVP datasets, and updates Room without overwriting unsynced edits. |
| SYNC-05 | Errors | Pending work is retained after failures. Error messages are actionable and contain no credentials or sensitive payloads. |
| SYNC-06 | Conflict recovery | A version conflict is visible at whole-trip level. The assigned Captain can explicitly choose **Keep local** to retry against the latest base remote timestamp while still authorized or **Use server** to discard that trip's pending local changes after confirmation. Remote submission/revoked permission disables Keep local; field-level merge is excluded. |

## 2. Non-functional requirements

| ID | Category | Requirement |
|---|---|---|
| NFR-01 | Architecture | UI, domain rules, repositories, local data, and remote data are separate and dependency direction remains inward toward domain contracts. |
| NFR-02 | Performance | Database/network work never blocks the main thread. Common list scrolling remains usable on a mid-range Android 8+ device. |
| NFR-03 | Reliability | Saved local entries survive rotation, backgrounding, process death, offline restart, and failed sync. |
| NFR-04 | Security | Every remote table has RLS enabled, explicit policies, and cross-business negative tests. |
| NFR-05 | Privacy | No continuous location is collected. Logs exclude passwords, tokens, invite codes, and full sensitive records. |
| NFR-06 | Accessibility | Text uses `sp`, dimensions use `dp`, touch targets are at least 48dp, fields have labels, and errors are not conveyed by color alone. |
| NFR-07 | Localization readiness | User-facing strings live in resources. MVP supports one language and one business currency without conversion. |
| NFR-08 | Maintainability | Kotlin/XML resources use consistent naming, shared models/contracts are documented, and feature changes link to issues. |
| NFR-09 | Testability | Financial, validation, state-transition, and sync-conflict policies are plain Kotlin and testable without Android UI. |
| NFR-10 | Data consistency | Remote timestamps and RLS are authoritative remotely; unsynced local edits are never silently overwritten by a pull. |

## 3. Assignment traceability

| Teacher requirement | CatchLog evidence |
|---|---|
| Full account lifecycle | AUTH-01 through AUTH-05 |
| Roles and access control | BIZ-01/02, vessel permissions, trip ownership, and RLS policies |
| At least one principal CRUD entity | TRIP-01 through TRIP-06; vessel and entry CRUD additionally |
| Multiple validated forms | Registration, login, profile, vessel, trip, catch, expense, and sale forms |
| Search | FIND-01 |
| Filtering and sorting | FIND-02/03 |
| Required screens | Authentication, home, trip lists/details, editors, vessels, export, and profile |
| Database | Room locally and Supabase Postgres remotely |
| UI/business/data separation | NFR-01 and architecture document |
| Data consistency and exceptions | OFF/SYNC/CALC requirements and testing gates |
| Real interactions rather than static screens | Offline trip workflow, synchronization, and financial calculations |
| Original additional value | Offline-first trip economics and single-writer sync |

## 4. MVP completion gate

The MVP is ready only when every high-priority issue is closed, all domain tests pass, debug builds succeed from a clean checkout, RLS cross-business tests pass, the airplane-mode/process-restart demonstration succeeds twice, account deletion is verified, and the final presentation uses only implemented behavior.

## 5. Explicit non-requirements

The teacher did not require Supabase, MVVM, cloud synchronization, CSV export, or a startup model; these are project choices. The teacher also did not require every Android component from the course. CatchLog uses components where they provide real value rather than adding unnecessary services or providers.
