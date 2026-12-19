# CatchLog MVP Contract

| Item | Value |
|---|---|
| Status | **Approved and merged on 2026-12-19 (PR #33) — implementation baseline** |
| Established | 2026-12-19 |
| Canonical for | Field names and types, role permissions, repository interfaces, result and error types |
| Linked issues | `CL-008`, `CL-009`, `CL-015`–`CL-018`, `CL-020`–`CL-029` |
| Implementation owner | Role A for contract and data/domain; Role B consumes the contract in UI/auth and reviews usability |

This is the single source of truth for names and contracts shared between the offline data layer, Supabase schema, and Android UI. If another document or issue conflicts with this file, follow this contract and correct the other document in the same pull request.

## 1. Conventions

- **IDs** are client-generated UUID v4 strings, stored as `TEXT` in Room and `uuid` in Postgres. Generate with `UUID.randomUUID().toString()`. IDs never change.
- **Time** values are `Long` UTC epoch milliseconds in domain and Room code. Remote DTOs map them to ISO-8601 UTC strings and Postgres `timestamptz`.
- **Money** is `Long` minor units. The MVP supports one currency per business, fixed when the business is registered, with two decimal digits. Do not use `Double` or `Float` for money.
- **Weight** is `Long` whole grams. Use integer arithmetic for totals and convert to kilograms only in the UI/CSV formatting layer, to at most three decimal places.
- **Optional text** is trimmed; a blank value becomes `null`. Required text is trimmed and must be nonblank.
- **Kotlin/domain names** use camelCase. **Room and Postgres column names** use snake_case.
- **Limits** are enforced at the domain boundary and reflected in the UI:
  - `fullName` 1–80 chars; `phone` max 32; `businessName` 1–100.
  - `email` valid address up to 254 chars; `password` 8–72 chars; `currentPassword` is required for password change.
  - `currencyCode` exactly 3 uppercase letters, supported two-decimal ISO 4217 currency.
  - `vessel.name` 1–80; `registrationNumber` max 40; vessel `notes` max 500.
  - `trip.generalArea` max 120; `trip.notes` max 1000; `species` 1–80; `qualityGrade` max 32; catch `notes` max 500.
  - `expense.note` max 300; `sale.buyerName` max 80.
  - Money/weight values must be positive where entered; validate before converting and use checked sums.
  - `departureAt`/`incurredAt`/`soldAt` are required positive timestamps; `returnAt` is optional and must be `>= departureAt` when present.

## 2. Enumerations

```kotlin
enum class UserRole { OWNER, CAPTAIN }

enum class TripStatus { DRAFT, ACTIVE, SUBMITTED }

enum class TripSort { DEPARTURE_NEWEST, DEPARTURE_OLDEST, RECENTLY_UPDATED }

enum class ExpenseCategory { FUEL, BAIT, ICE, OTHER }

enum class SyncState {
    CLEAN,     // matches acknowledged remote state; not dirty
    PENDING,   // local create/update/tombstone waiting to push; dirty
    SYNCING,   // transient state while this row is being pushed
    ERROR,     // last attempt failed; row remains dirty and retryable/resolvable
    CONFLICT   // remote changed while local row was dirty; excluded until resolved
}

enum class SyncErrorCode {
    NETWORK, AUTH, FORBIDDEN, VALIDATION, CONFLICT, UNKNOWN
}

enum class ConflictResolution { KEEP_LOCAL, USE_SERVER }
```

`syncState != CLEAN` is the definition of a **dirty** record. No separate `dirty` boolean is stored.

## 3. Common sync metadata

Every persisted synchronized entity (`Profile`, `Business`, `Vessel`, `Trip`, `CatchEntry`, `Expense`, `Sale`) has:

| Domain field | Room column | Remote mapping | Type | Rule |
|---|---|---|---|---|
| `id` | `id` | `id` | `String` / UUID | Client-generated, immutable primary key |
| `createdAt` | `created_at` | `created_at` | `Long` | Set once at first local creation |
| `localUpdatedAt` | `local_updated_at` | *local only* | `Long` | Updated on every local write; used for recently-updated sorting |
| `remoteUpdatedAt` | `remote_updated_at` | `updated_at` | `Long?` | Last server `updated_at` acknowledged or pulled; `null` until first successful sync. Server `updated_at` is managed by the backend trigger and is authoritative for conflict checks. |
| `syncState` | `sync_state` | *local only* | `SyncState` | Local write metadata; see state rules below |
| `lastSyncError` | `last_sync_error` | *local only* | `SyncErrorCode?` | Null unless the row is `ERROR`/`CONFLICT`; never stores server payloads or tokens |

### Operational tombstones

`Vessel`, `Trip`, `CatchEntry`, `Expense`, and `Sale` also have:

| Domain field | Room column | Remote mapping | Type | Rule |
|---|---|---|---|---|
| `deletedAt` | `deleted_at` | `deleted_at` | `Long?` | `null` for active rows. A value marks a tombstone; normal queries exclude it. Only explicit allowed deletes set it. |

`Profile` and `Business` do not use tombstones: account deletion is a server-side account operation, and business/schema lifecycle is handled through trusted registration/account flows.

### Local sync rules

- Every local business create/update/tombstone sets `syncState = PENDING`, clears `lastSyncError`, updates `localUpdatedAt`, and writes the business row in the **same Room transaction**.
- The sync engine selects eligible dirty synchronized records (`PENDING` plus retryable `ERROR`; never `CONFLICT`) and pushes them by UUID in dependency order. It uses stable IDs on every retry; a retry never generates a new ID.
- Push sets `SYNCING` only for the active attempt. A stale `SYNCING` row is reset to `PENDING` at the start of a retry. Moving an `ERROR` row into `SYNCING` clears its stale transient state before retrying; if it fails again, it returns to `ERROR`.
- After confirmed server success, update `remoteUpdatedAt`, clear `lastSyncError`, and set `CLEAN`. On failure, preserve local data, set `ERROR`, and store only a safe `SyncErrorCode` (except rows already in `CONFLICT`, which stay `CONFLICT` for explicit whole-trip recovery).
- Pull merge updates clean rows from remote data (`syncState = CLEAN`, `lastSyncError = null`, `remoteUpdatedAt = remote.updated_at`). It **never overwrites a dirty local row**. If a dirty row's remote version has changed, preserve local data and set `CONFLICT`.
- A row with `CONFLICT` is not pushed automatically. Conflicts are grouped by trip and resolved only with the explicit whole-trip choice in §5.
- Deletions are never inferred from missing rows during a full pull; tombstones communicate deletions.
- `lastSuccessfulSyncAt` is UI/status storage updated only after a complete successful push/pull/merge pass. It is never a pull filter or data cursor.

There is no outbox table, incremental pull cursor, or pagination in the MVP.

## 4. Entity fields

Every entity below has the common metadata in §3. Fields are listed in domain camelCase; Room/remote columns use their snake_case equivalents.

### Profile (current authenticated user's cached profile/membership)

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | UUID matching the Supabase Auth user ID |
| `fullName` | `String` | No | 1–80 chars, trimmed |
| `phone` | `String?` | Yes | Trimmed; blank becomes `null`; max 32 |
| `businessId` | `String?` | Yes | Current business UUID; null for an unassigned Captain after Owner deletion; server-controlled |
| `role` | `UserRole?` | Yes | `OWNER` or `CAPTAIN`; null exactly when unassigned; server-controlled, never client-editable |

Auth email belongs to the Supabase Auth session and `SessionState`, not to the editable profile. A client may update only `fullName` and `phone`.

### Business

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | Business UUID |
| `ownerId` | `String` | No | Auth user UUID; one business per Owner in the MVP |
| `name` | `String` | No | 1–100 chars |
| `currencyCode` | `String` | No | 3 uppercase letters; fixed at registration; no conversion |

### Vessel

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | Vessel UUID |
| `businessId` | `String` | No | Owning business UUID |
| `name` | `String` | No | 1–80 chars; case-insensitively unique among nondeleted vessels in the business |
| `registrationNumber` | `String?` | Yes | Max 40 chars |
| `notes` | `String?` | Yes | Max 500 chars |
| `deletedAt` | `Long?` | Yes | Tombstone; Owner-only delete and only when no nondeleted trip references the vessel |

### Trip (principal CRUD entity)

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | Trip UUID |
| `businessId` | `String` | No | Owning business UUID |
| `tripReference` | `String` | No | Display reference generated once at creation: `TR-YYYYMMDD-XXXXXX` (UTC departure date + first 6 uppercase hex characters of UUID). Immutable; not a security identity. |
| `vesselId` | `String` | No | Vessel in the same business; must be active/nondeleted |
| `captainId` | `String?` | Yes | Auth UUID of assigned Captain. Required for `DRAFT`/`ACTIVE`; may become null only for `SUBMITTED` history after that Captain's account is deleted. Set to the creating Captain; immutable through normal trip updates. |
| `captainNameSnapshot` | `String` | No | Nonblank Captain display name captured at creation; preserved for historical reports if the account is later deleted |
| `status` | `TripStatus` | No | `DRAFT`, `ACTIVE`, or `SUBMITTED`; changed only by start/submit commands |
| `departureAt` | `Long` | No | UTC epoch ms; required and part of the trip input |
| `returnAt` | `Long?` | Yes | Optional; if present must be `>= departureAt` |
| `generalArea` | `String?` | Yes | Optional free text; max 120 chars; no GPS coordinates |
| `notes` | `String?` | Yes | Optional; max 1000 chars |
| `submittedAt` | `Long?` | Yes | Set once on `ACTIVE -> SUBMITTED`; required when status is `SUBMITTED`, otherwise null |
| `deletedAt` | `Long?` | Yes | Allowed only for `DRAFT`; tombstoned with all nondeleted children in one transaction |

### CatchEntry

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | Entry UUID |
| `businessId` | `String` | No | Must equal parent trip's `businessId` |
| `tripId` | `String` | No | Same-business parent trip; never changes after creation |
| `species` | `String` | No | 1–80 chars; free text in the MVP |
| `weightGrams` | `Long` | No | Greater than zero |
| `qualityGrade` | `String?` | Yes | Optional; max 32 chars |
| `notes` | `String?` | Yes | Optional; max 500 chars |
| `deletedAt` | `Long?` | Yes | Tombstone; parent must be editable by assigned Captain |

### Expense

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | Entry UUID |
| `businessId` | `String` | No | Must equal parent trip's `businessId` |
| `tripId` | `String` | No | Same-business parent trip; never changes after creation |
| `category` | `ExpenseCategory` | No | `FUEL`, `BAIT`, `ICE`, or `OTHER` |
| `amountMinor` | `Long` | No | Greater than zero; business currency minor units |
| `note` | `String?` | Yes | Optional; max 300 chars |
| `incurredAt` | `Long` | No | Required UTC epoch ms |
| `deletedAt` | `Long?` | Yes | Tombstone; parent must be editable by assigned Captain |

### Sale

| Field | Type | Null? | Rule |
|---|---|---|---|
| `id` | `String` | No | Entry UUID |
| `businessId` | `String` | No | Must equal parent trip's `businessId` |
| `tripId` | `String` | No | Same-business parent trip; never changes after creation |
| `species` | `String` | No | 1–80 chars; free text |
| `weightGrams` | `Long` | No | Greater than zero |
| `buyerName` | `String?` | Yes | Optional; max 80 chars |
| `totalAmountMinor` | `Long` | No | Greater than zero; business currency minor units |
| `soldAt` | `Long` | No | Required UTC epoch ms |
| `deletedAt` | `Long?` | Yes | Tombstone; parent must be editable by assigned Captain |

### CaptainInvite (remote-only in the MVP)

`CaptainInvite` is generated online by an Owner and is not cached in Room. Fields returned to the UI: `id: String`, `businessId: String`, `code: String`, `expiresAt: Long`, `usedAt: Long?`, `usedBy: String?`. The code is opaque, single-use, expiring, and must never be logged. Existing MVP registration joins the Captain through the invite; no invitation list screen is required.

## 5. Permissions and domain rules

### 5.1 Operation matrix

| Operation | Owner | Captain | Other business / signed out |
|---|---|---|---|
| Read/update own profile; change password; logout; delete own account | Own profile only | Own profile only | Denied |
| Read business identity | Own business | Assigned business | Denied / not visible |
| Create Captain invite | Own business only, online | Denied | Denied |
| Read active vessels | Own business | Assigned business | Denied |
| Create/update/delete vessel | Own business; delete only unreferenced vessel | **Read-only; denied writes** | Denied |
| Read trips | All trips in own business | Only trips assigned to self | Denied |
| Create trip | Denied | Captain only; `captainId` is self; starts `DRAFT` | Denied |
| Edit trip metadata (`vesselId`, `departureAt`, `returnAt`, `generalArea`, `notes`) | Denied (read-only) | Assigned Captain only; `DRAFT` or `ACTIVE` only | Denied |
| Delete trip | Denied | Assigned Captain only; `DRAFT` only; tombstones children in one transaction | Denied |
| Start trip (`DRAFT -> ACTIVE`) | Denied | Assigned Captain only; active vessel, departure time, Captain, and date order must be valid | Denied |
| Submit trip (`ACTIVE -> SUBMITTED`) | Denied | Assigned Captain only; requires at least one nondeleted catch and one nondeleted sale; sets `submittedAt`; freezes trip and children | Denied |
| Read catches, expenses, sales | All entries of readable business trips | Only entries of own assigned trips | Denied |
| Create/edit/delete entries | Denied (read-only) | Assigned Captain only; own trip in `DRAFT` or `ACTIVE`; child `businessId` must equal parent | Denied |
| Sync / observe sync status | Own business scope | Own assigned-trip scope plus shared business/vessel data | Denied |
| Resolve a whole-trip conflict | No local mutation conflict in normal flow | Assigned Captain; **Keep local** only while still authorized; **Use server** requires confirmation | Denied |

Rules:

- **Owner is read-only for all operational trips and entries.** Only the assigned Captain can create, edit, delete, start, submit, or mutate trip children.
- **Submitted is immutable for every role.** There are no backward transitions or post-submission corrections in the MVP.
- **Business membership and role are server-controlled.** Registration creates an Owner business; Captain registration consumes a valid, unused, unexpired invite. Registration, invite generation, password change, and account deletion require connectivity.
- **Authorization lookup:** an inaccessible business or another Captain's trip behaves as `NotFound` during repository lookup, never leaking existence. An authenticated role that is known but not allowed gets `PermissionDenied`; no session gives `AuthenticationRequired`.
- **Check order for mutations:** authenticated session → membership/role/ownership → record state → input validation. State errors win over field errors only after authentication and authorization pass.
- **Vessel deletion** is blocked while any nondeleted trip references it; the failed delete leaves both vessel and trips unchanged.
- **Draft deletion** tombstones the trip and all nondeleted catch/expense/sale children in one Room transaction, marking each dirty. No physical hard-delete cascade is used for synchronized history.
- **Captain account deletion** is blocked while the Captain has `DRAFT` or `ACTIVE` assigned trips. Once eligible, submitted business history remains readable with `captainNameSnapshot` preserved and `captainId` cleared server-side.
- **Owner account deletion** deletes the Owner's business data and unassigns its Captains; it does not delete other Captains' Auth accounts. An unassigned Captain can edit their profile, delete their account, log out, or sign in, but accesses no business data until a future rejoin feature exists.
- **Owner/Captain conflict recovery:** a conflict is surfaced at whole-trip granularity. **Keep local** retries only if the current actor is still the authorized Captain and the trip status still permits the local action; **Use server** replaces that trip's pending local changes after explicit confirmation. No field-level merge or automatic last-write-wins exists.
- In all cases, remote Row Level Security repeats these rules; Android role checks are usability only.

## 6. Repository contracts

All repositories derive the current user/business/role from the authenticated session and cached membership. **No caller-supplied `businessId`, `userId`, `role`, `captainId`, status, tombstone, ID, or sync metadata is trusted for a mutation.** Observable queries emit domain state; expected mutation failures return `AppResult.Failure` and do not throw. Coroutine `CancellationException` must be rethrown, not mapped to `Unexpected`.

### Shared session and inputs

```kotlin
sealed interface SessionState {
    data object Loading : SessionState
    data object Unauthenticated : SessionState
    data class Authenticated(val userId: String, val email: String) : SessionState
}

data class OwnerRegistrationInput(
    val fullName: String, val email: String, val password: String,
    val businessName: String, val currencyCode: String
)

data class CaptainRegistrationInput(
    val fullName: String, val email: String, val password: String, val inviteCode: String
)

data class ProfileUpdateInput(val fullName: String, val phone: String?)

data class DeleteAccountInput(val confirmationEmail: String)

data class VesselInput(
    val name: String, val registrationNumber: String?, val notes: String?
)

data class TripInput(
    val vesselId: String, val departureAt: Long,
    val returnAt: Long?, val generalArea: String?, val notes: String?
)

data class TripQuery(
    val search: String = "",
    val status: TripStatus? = null,
    val departureFrom: Long? = null,
    val departureTo: Long? = null,
    val vesselId: String? = null,
    val sort: TripSort = TripSort.DEPARTURE_NEWEST
)

data class CatchInput(
    val species: String, val weightGrams: Long,
    val qualityGrade: String?, val notes: String?
)

data class ExpenseInput(
    val category: ExpenseCategory, val amountMinor: Long,
    val note: String?, val incurredAt: Long
)

data class SaleInput(
    val species: String, val weightGrams: Long,
    val buyerName: String?, val totalAmountMinor: Long, val soldAt: Long
)
```

All inputs are validated at the domain boundary. Inputs are immutable data classes; the UI never builds Room entities or remote DTOs.

### `AuthRepository`

```kotlin
interface AuthRepository {
    fun observeSession(): Flow<SessionState>
    fun observeProfile(): Flow<UserProfile?>

    suspend fun registerOwner(input: OwnerRegistrationInput): AppResult<Unit>
    suspend fun registerCaptain(input: CaptainRegistrationInput): AppResult<Unit>
    suspend fun login(email: String, password: String): AppResult<Unit>
    suspend fun logout(): AppResult<Unit>

    suspend fun updateProfile(input: ProfileUpdateInput): AppResult<UserProfile>
    suspend fun changePassword(currentPassword: String, newPassword: String): AppResult<Unit>
    suspend fun deleteAccount(input: DeleteAccountInput): AppResult<Unit>
}
```

`UserProfile` exposes `id`, `fullName`, `phone`, `businessId`, `role`, and read-only sync status. `deleteAccount` requires the typed email to equal the signed-in email and requires connectivity; local data/session are cleared only after the server confirms deletion.

### `BusinessRepository`

```kotlin
interface BusinessRepository {
    fun observeBusiness(): Flow<Business?>
    suspend fun createCaptainInvite(): AppResult<CaptainInvite>
}
```

`observeBusiness()` emits `null` when the signed-in user is unassigned or has no cached business. `createCaptainInvite()` is Owner-only and returns `NetworkRequired` when offline.

### `VesselRepository`

```kotlin
interface VesselRepository {
    fun observeVessels(): Flow<List<Vessel>>
    fun observeVessel(vesselId: String): Flow<Vessel?>

    suspend fun createVessel(input: VesselInput): AppResult<Vessel>
    suspend fun updateVessel(vesselId: String, input: VesselInput): AppResult<Vessel>
    suspend fun deleteVessel(vesselId: String): AppResult<Unit>
}
```

List/detail queries never return tombstones or another business's vessels. Writes are Owner-only. `deleteVessel` returns `VesselInUse` when any nondeleted trip references it and changes nothing.

### `TripRepository`

```kotlin
interface TripRepository {
    fun observeTrips(query: TripQuery = TripQuery()): Flow<List<Trip>>
    fun observeTrip(tripId: String): Flow<Trip?>

    suspend fun createTrip(input: TripInput): AppResult<Trip>
    suspend fun updateTrip(tripId: String, input: TripInput): AppResult<Trip>
    suspend fun deleteDraftTrip(tripId: String): AppResult<Unit>
    suspend fun startTrip(tripId: String): AppResult<Trip>
    suspend fun submitTrip(tripId: String): AppResult<Trip>
}
```

- `createTrip` creates a `DRAFT` with `captainId` equal to the signed-in Captain, `captainNameSnapshot` from their cached profile, and a generated `tripReference`.
- `updateTrip` edits only the metadata fields in `TripInput` on `DRAFT`/`ACTIVE` trips owned by the assigned Captain; it cannot change status, Captain, business, reference, snapshots, timestamps, or sync metadata.
- Search matches trimmed case-insensitive text in `tripReference`, `generalArea`, `notes`, and vessel name. Filters combine by AND; sorting ties break on trip UUID. Tombstoned trips and other Captains' trips are excluded.
- `submitTrip` rejects missing catch/sale data and records `submittedAt`; a repeated submit by the same assigned Captain after success is idempotent and does not create a second dirty transition.

### `TripEntryRepository`

```kotlin
data class TripEntries(
    val catches: List<CatchEntry> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val sales: List<Sale> = emptyList()
)

interface TripEntryRepository {
    fun observeEntries(tripId: String): Flow<TripEntries>

    suspend fun addCatch(tripId: String, input: CatchInput): AppResult<CatchEntry>
    suspend fun updateCatch(entryId: String, input: CatchInput): AppResult<CatchEntry>
    suspend fun deleteCatch(entryId: String): AppResult<Unit>

    suspend fun addExpense(tripId: String, input: ExpenseInput): AppResult<Expense>
    suspend fun updateExpense(entryId: String, input: ExpenseInput): AppResult<Expense>
    suspend fun deleteExpense(entryId: String): AppResult<Unit>

    suspend fun addSale(tripId: String, input: SaleInput): AppResult<Sale>
    suspend fun updateSale(entryId: String, input: SaleInput): AppResult<Sale>
    suspend fun deleteSale(entryId: String): AppResult<Unit>
}
```

Every method authorizes through the parent trip in the same transaction. `update*`/`delete*` derive the parent from `entryId`; entries cannot move between trips or businesses. Returned lists exclude tombstones and are ordered by `createdAt ASC, id ASC` for deterministic display. Catch inputs have no separate count field; weight is the single quantity in this MVP.

### `ReportRepository`

```kotlin
data class TripFinancialSummary(
    val tripId: String,
    val currencyCode: String,
    val totalRevenueMinor: Long,
    val totalOperatingCostMinor: Long,
    val estimatedResultMinor: Long,
    val catchCount: Int,
    val expenseCount: Int,
    val saleCount: Int,
    val totalCatchWeightGrams: Long
)

data class TripReportSnapshot(
    val trip: Trip,
    val vesselName: String?,
    val entries: TripEntries,
    val summary: TripFinancialSummary
)

interface ReportRepository {
    fun observeTripSummary(tripId: String): Flow<TripFinancialSummary>
    suspend fun getTripReportSnapshot(tripId: String): AppResult<TripReportSnapshot>
}
```

Calculations exclude tombstones, use checked integer arithmetic, and never double-count rows across joins. `getTripReportSnapshot` works offline from Room and never mutates data.

### `SyncRepository`

```kotlin
data class SyncStatus(
    val isRunning: Boolean = false,
    val pendingCount: Int = 0,
    val conflictTripIds: Set<String> = emptySet(),
    val lastSuccessfulSyncAt: Long? = null,
    val lastError: SyncErrorCode? = null
)

data class SyncSummary(
    val pushedCount: Int,
    val pulledCount: Int,
    val pendingCount: Int,
    val conflictTripIds: Set<String>,
    val completedAt: Long
)

interface SyncRepository {
    fun observeSyncStatus(): Flow<SyncStatus>
    suspend fun syncNow(): AppResult<SyncSummary>
    suspend fun resolveTripConflict(tripId: String, resolution: ConflictResolution): AppResult<Unit>
}
```

`syncNow()` is the single entry point for both manual sync and the WorkManager worker and prevents concurrent runs. `pendingCount` counts records with `syncState != CLEAN`. A success result means a sync pass completed; any remaining pending/conflict counts are reported in the summary. Preconditions or fatal pass failures return an `AppError` instead. Last-success time updates only after a complete successful pass.

## 7. Result and error contract

```kotlin
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

enum class TripOperation {
    EDIT_TRIP, DELETE_TRIP, START_TRIP, SUBMIT_TRIP,
    ADD_CATCH, EDIT_CATCH, DELETE_CATCH,
    ADD_EXPENSE, EDIT_EXPENSE, DELETE_EXPENSE,
    ADD_SALE, EDIT_SALE, DELETE_SALE
}

enum class ValidationCode {
    REQUIRED, TOO_LONG, OUT_OF_RANGE, INVALID_FORMAT,
    DUPLICATE_NAME, INVALID_DATE_RANGE, INVALID_INVITE
}

data class FieldError(val field: String, val code: ValidationCode)

sealed interface AppError {
    data class Validation(val fieldErrors: List<FieldError>) : AppError
    data object InvalidCredentials : AppError
    data object AuthenticationRequired : AppError
    data object PermissionDenied : AppError
    data object NotFound : AppError
    data object VesselInUse : AppError
    data object NetworkRequired : AppError
    data class InvalidTripState(
        val currentStatus: TripStatus,
        val operation: TripOperation
    ) : AppError
    data class Conflict(val tripId: String) : AppError
    data class Sync(val reason: SyncErrorCode) : AppError
    data object Unexpected : AppError
}
```

### Error usage

| Error | When to use | Expected UI behavior |
|---|---|---|
| `Validation` | Input fails required/format/range/duplicate/date checks. `field` equals the input property name, e.g. `"weightGrams"`, `"inviteCode"` | Show inline field errors without clearing valid input |
| `InvalidCredentials` | Login email/password rejected | Show form-level message; no sensitive detail |
| `AuthenticationRequired` | No valid local session or remote session expired | Explain re-authentication; route to login when appropriate |
| `PermissionDenied` | Authenticated role is not allowed (Owner writes trip data, Captain writes vessels, non-Owner generates invite, etc.) | Hide/disable actions; if reached directly, show a clear non-destructive message |
| `NotFound` | Record is tombstoned, missing, or outside the current user's accessible scope; includes other business IDs and other Captains' trips | Generic non-leaky message; do not reveal whether another business owns it |
| `VesselInUse` | Owner tries to delete a vessel referenced by a nondeleted trip | Explain that the vessel is used by a trip; leave vessel and trips unchanged |
| `NetworkRequired` | Action cannot complete offline: register/login, invite generation, account deletion, or a sync precondition requiring a session | State that connectivity is required; preserve local work and entered form data |
| `InvalidTripState` | Assigned Captain attempts a mutation forbidden by status (e.g. edit submitted trip, add entry after submission, delete active trip) | Explain that the trip is read-only/submitted; refresh visible state |
| `Conflict` | Unresolved whole-trip synchronization conflict blocks the requested operation | Show conflict explanation and whole-trip recovery choices |
| `Sync` | Sync pass failed for network/auth/validation/server reasons | Show safe sync status; retry only where appropriate; never loop deterministic failures |
| `Unexpected` | Uncaught non-cancellation exception or corrupted/unexpected local state | Generic message and safe log; never show stack traces, SQL, tokens, or raw backend bodies |

### Error rules

- Expected errors never escape repository or ViewModel methods as exceptions; they return `AppResult.Failure`.
- Domain models do not contain localized UI strings. The UI maps `FieldError.field`/`ValidationCode`, `TripOperation`, and `SyncErrorCode` to string resources.
- Do not log passwords, tokens, invite codes, full personal profiles, or complete financial payloads. Logs contain only non-sensitive identifiers/categories needed for diagnosis.
- If a server/remote error cannot be mapped safely, return `Unexpected` or the specific safe `AppError`; never forward raw PostgREST or SQL error text to the UI.
- `Unexpected` is the fallback for non-cancellation failures only; `CancellationException` is rethrown so structured concurrency works correctly.

## 8. Canonical decisions and review checklist

- [x] Owners manage vessels; Captains read active vessels only.
- [x] Trip fields are `tripReference`, `vesselId`, `captainId`, `captainNameSnapshot`, `status`, `departureAt`, optional `returnAt`, `generalArea`, `notes`, `submittedAt`, plus common metadata and tombstone.
- [x] Money is integer minor units; weight is integer grams; currency is fixed per business.
- [x] Local sync metadata is `createdAt`, `localUpdatedAt`, `remoteUpdatedAt`, `syncState`, `lastSyncError`, and operational `deletedAt`.
- [x] `captainId` may be null only for submitted history after Captain deletion; `captainNameSnapshot` preserves display.
- [x] No outbox table, pull cursor, pagination, multiple writers, or field-level merge exists in the MVP.
- [x] `CL-008` implements these exact names and signatures; `CL-009` mirrors the remote columns and RLS; Role B consumes the repository contracts/fakes.

## 9. Intentionally deferred

Not part of this contract: realtime updates, multi-device simultaneous editing, post-submission corrections, currency conversion, editable emails/business settings, Captain rejoin flow after unassigning, offline invite creation, PDF/report charts, GPS/photos/weather/hardware, and production legal/regulatory records.
