package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.postgrest
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Supabase PostgREST implementation of [SyncRemote] using the authenticated
 * Supabase client session. RLS enforces membership/role scope; this class adds
 * stable-UUID idempotent inserts/patches with expected `updated_at` filters and
 * maps transport/RLS/validation failures to safe AppError values.
 */
class SupabaseSyncRemote(
    private val client: SupabaseClient,
    private val clock: () -> Long = System::currentTimeMillis,
) : SyncRemote {

    override suspend fun pushProfile(profile: UserProfile): AppResult<RemoteWriteResult<UserProfile>> {
        val payload = buildJsonObject {
            put("full_name", profile.fullName)
            putNullable("phone", profile.phone)
        }
        return updateWithExpected(
            table = "profiles",
            payload = payload,
            id = profile.id,
            expectedRemoteUpdatedAt = profile.remoteUpdatedAt,
            toDomain = { row: ProfileRow -> row.toDomain(clock()) },
            matches = { remote -> remote.fullName == profile.fullName && remote.phone == profile.phone },
        )
    }

    override suspend fun pushVessel(vessel: Vessel): AppResult<RemoteWriteResult<Vessel>> {
        val id = vessel.id
        val expected = vessel.remoteUpdatedAt
        return if (expected == null) {
            val payload = buildJsonObject {
                put("id", vessel.id)
                put("business_id", vessel.businessId)
                put("name", vessel.name)
                putNullable("registration_number", vessel.registrationNumber)
                putNullable("notes", vessel.notes)
                put("created_at", formatTimestamp(vessel.createdAt))
                putNullable("deleted_at", vessel.deletedAt?.let(::formatTimestamp))
            }
            insertWithIdempotent(
                table = "vessels",
                payload = payload,
                id = id,
                toDomain = { row: VesselRow -> row.toDomain(clock()) },
                matches = { remote ->
                    remote.businessId == vessel.businessId &&
                        remote.name == vessel.name &&
                        remote.registrationNumber == vessel.registrationNumber &&
                        remote.notes == vessel.notes &&
                        remote.deletedAt == vessel.deletedAt
                },
            )
        } else {
            val payload = buildJsonObject {
                put("name", vessel.name)
                putNullable("registration_number", vessel.registrationNumber)
                putNullable("notes", vessel.notes)
                putNullable("deleted_at", vessel.deletedAt?.let(::formatTimestamp))
            }
            updateWithExpected(
                table = "vessels",
                payload = payload,
                id = id,
                expectedRemoteUpdatedAt = expected,
                toDomain = { row: VesselRow -> row.toDomain(clock()) },
                matches = { remote ->
                    remote.name == vessel.name &&
                        remote.registrationNumber == vessel.registrationNumber &&
                        remote.notes == vessel.notes &&
                        remote.deletedAt == vessel.deletedAt
                },
            )
        }
    }

    override suspend fun pushTripBase(trip: Trip): AppResult<RemoteWriteResult<Trip>> {
        val id = trip.id
        val expected = trip.remoteUpdatedAt
        return if (expected == null) {
            val payload = buildJsonObject {
                put("id", trip.id)
                put("business_id", trip.businessId)
                put("trip_reference", trip.tripReference)
                put("vessel_id", trip.vesselId)
                putNullable("captain_id", trip.captainId)
                put("captain_name_snapshot", trip.captainNameSnapshot)
                put("status", TripStatus.DRAFT.name)
                put("departure_at", formatTimestamp(trip.departureAt))
                putNullable("return_at", trip.returnAt?.let(::formatTimestamp))
                putNullable("general_area", trip.generalArea)
                putNullable("notes", trip.notes)
                put("submitted_at", JsonNull)
                put("created_at", formatTimestamp(trip.createdAt))
                put("deleted_at", JsonNull)
            }
            insertWithIdempotent(
                table = "trips",
                payload = payload,
                id = id,
                toDomain = { row: TripRow -> row.toDomain(clock()) },
                matches = { remote -> matchesTripBase(remote, trip) },
            )
        } else {
            val payload = buildJsonObject {
                put("vessel_id", trip.vesselId)
                put("departure_at", formatTimestamp(trip.departureAt))
                putNullable("return_at", trip.returnAt?.let(::formatTimestamp))
                putNullable("general_area", trip.generalArea)
                putNullable("notes", trip.notes)
            }
            updateWithExpected(
                table = "trips",
                payload = payload,
                id = id,
                expectedRemoteUpdatedAt = expected,
                toDomain = { row: TripRow -> row.toDomain(clock()) },
                matches = { remote -> matchesTripMetadata(remote, trip) },
            )
        }
    }

    override suspend fun pushTripStatus(
        tripId: String,
        targetStatus: TripStatus,
        expectedRemoteUpdatedAt: Long,
    ): AppResult<RemoteWriteResult<Trip>> {
        val payload = buildJsonObject { put("status", targetStatus.name) }
        return updateWithExpected(
            table = "trips",
            payload = payload,
            id = tripId,
            expectedRemoteUpdatedAt = expectedRemoteUpdatedAt,
            toDomain = { row: TripRow -> row.toDomain(clock()) },
            matches = { remote -> remote.status == targetStatus },
        )
    }

    override suspend fun pushTripTombstone(trip: Trip): AppResult<RemoteWriteResult<Trip>> {
        val deletedAt = trip.deletedAt
            ?: return AppResult.Failure(AppError.Sync(SyncErrorCode.VALIDATION))
        val expected = trip.remoteUpdatedAt
        return if (expected == null) {
            val payload = buildJsonObject {
                put("id", trip.id)
                put("business_id", trip.businessId)
                put("trip_reference", trip.tripReference)
                put("vessel_id", trip.vesselId)
                putNullable("captain_id", trip.captainId)
                put("captain_name_snapshot", trip.captainNameSnapshot)
                put("status", TripStatus.DRAFT.name)
                put("departure_at", formatTimestamp(trip.departureAt))
                putNullable("return_at", trip.returnAt?.let(::formatTimestamp))
                putNullable("general_area", trip.generalArea)
                putNullable("notes", trip.notes)
                put("submitted_at", JsonNull)
                put("created_at", formatTimestamp(trip.createdAt))
                put("deleted_at", formatTimestamp(deletedAt))
            }
            insertWithIdempotent(
                table = "trips",
                payload = payload,
                id = trip.id,
                toDomain = { row: TripRow -> row.toDomain(clock()) },
                matches = { remote ->
                    matchesTripBase(remote, trip) &&
                        remote.status == TripStatus.DRAFT &&
                        remote.deletedAt == deletedAt
                },
            )
        } else {
            val payload = buildJsonObject { put("deleted_at", formatTimestamp(deletedAt)) }
            updateWithExpected(
                table = "trips",
                payload = payload,
                id = trip.id,
                expectedRemoteUpdatedAt = expected,
                toDomain = { row: TripRow -> row.toDomain(clock()) },
                matches = { remote ->
                    remote.status == TripStatus.DRAFT && remote.deletedAt == deletedAt
                },
            )
        }
    }

    override suspend fun pushCatch(entry: CatchEntry): AppResult<RemoteWriteResult<CatchEntry>> {
        val expected = entry.remoteUpdatedAt
        return if (expected == null) {
            val payload = buildJsonObject {
                put("id", entry.id)
                put("business_id", entry.businessId)
                put("trip_id", entry.tripId)
                put("species", entry.species)
                put("weight_grams", entry.weightGrams)
                putNullable("quality_grade", entry.qualityGrade)
                putNullable("notes", entry.notes)
                put("created_at", formatTimestamp(entry.createdAt))
                putNullable("deleted_at", entry.deletedAt?.let(::formatTimestamp))
            }
            insertWithIdempotent(
                table = "catch_entries",
                payload = payload,
                id = entry.id,
                toDomain = { row: CatchEntryRow -> row.toDomain(clock()) },
                matches = { remote -> matchesCatch(remote, entry) && remote.createdAt == entry.createdAt },
            )
        } else {
            val payload = buildJsonObject {
                put("species", entry.species)
                put("weight_grams", entry.weightGrams)
                putNullable("quality_grade", entry.qualityGrade)
                putNullable("notes", entry.notes)
                putNullable("deleted_at", entry.deletedAt?.let(::formatTimestamp))
            }
            updateWithExpected(
                table = "catch_entries",
                payload = payload,
                id = entry.id,
                expectedRemoteUpdatedAt = expected,
                toDomain = { row: CatchEntryRow -> row.toDomain(clock()) },
                matches = { remote -> matchesCatch(remote, entry) },
            )
        }
    }

    override suspend fun pushExpense(expense: Expense): AppResult<RemoteWriteResult<Expense>> {
        val expected = expense.remoteUpdatedAt
        return if (expected == null) {
            val payload = buildJsonObject {
                put("id", expense.id)
                put("business_id", expense.businessId)
                put("trip_id", expense.tripId)
                put("category", expense.category.name)
                put("amount_minor", expense.amountMinor)
                putNullable("note", expense.note)
                put("incurred_at", formatTimestamp(expense.incurredAt))
                put("created_at", formatTimestamp(expense.createdAt))
                putNullable("deleted_at", expense.deletedAt?.let(::formatTimestamp))
            }
            insertWithIdempotent(
                table = "expenses",
                payload = payload,
                id = expense.id,
                toDomain = { row: ExpenseRow -> row.toDomain(clock()) },
                matches = { remote -> matchesExpense(remote, expense) && remote.createdAt == expense.createdAt },
            )
        } else {
            val payload = buildJsonObject {
                put("category", expense.category.name)
                put("amount_minor", expense.amountMinor)
                putNullable("note", expense.note)
                put("incurred_at", formatTimestamp(expense.incurredAt))
                putNullable("deleted_at", expense.deletedAt?.let(::formatTimestamp))
            }
            updateWithExpected(
                table = "expenses",
                payload = payload,
                id = expense.id,
                expectedRemoteUpdatedAt = expected,
                toDomain = { row: ExpenseRow -> row.toDomain(clock()) },
                matches = { remote -> matchesExpense(remote, expense) },
            )
        }
    }

    override suspend fun pushSale(sale: Sale): AppResult<RemoteWriteResult<Sale>> {
        val expected = sale.remoteUpdatedAt
        return if (expected == null) {
            val payload = buildJsonObject {
                put("id", sale.id)
                put("business_id", sale.businessId)
                put("trip_id", sale.tripId)
                put("species", sale.species)
                put("weight_grams", sale.weightGrams)
                putNullable("buyer_name", sale.buyerName)
                put("total_amount_minor", sale.totalAmountMinor)
                put("sold_at", formatTimestamp(sale.soldAt))
                put("created_at", formatTimestamp(sale.createdAt))
                putNullable("deleted_at", sale.deletedAt?.let(::formatTimestamp))
            }
            insertWithIdempotent(
                table = "sales",
                payload = payload,
                id = sale.id,
                toDomain = { row: SaleRow -> row.toDomain(clock()) },
                matches = { remote -> matchesSale(remote, sale) && remote.createdAt == sale.createdAt },
            )
        } else {
            val payload = buildJsonObject {
                put("species", sale.species)
                put("weight_grams", sale.weightGrams)
                putNullable("buyer_name", sale.buyerName)
                put("total_amount_minor", sale.totalAmountMinor)
                put("sold_at", formatTimestamp(sale.soldAt))
                putNullable("deleted_at", sale.deletedAt?.let(::formatTimestamp))
            }
            updateWithExpected(
                table = "sales",
                payload = payload,
                id = sale.id,
                expectedRemoteUpdatedAt = expected,
                toDomain = { row: SaleRow -> row.toDomain(clock()) },
                matches = { remote -> matchesSale(remote, sale) },
            )
        }
    }

    override suspend fun pullAll(): AppResult<RemoteSnapshot> {
        return try {
            val now = clock()
            val profile = client.postgrest.from("profiles")
                .select()
                .decodeList<ProfileRow>()
                .firstOrNull()
                ?.toDomain(now)
            val business = client.postgrest.from("businesses")
                .select()
                .decodeList<BusinessRow>()
                .firstOrNull()
                ?.toDomain(now)
            val vessels = client.postgrest.from("vessels")
                .select()
                .decodeList<VesselRow>()
                .map { it.toDomain(now) }
            val trips = client.postgrest.from("trips")
                .select()
                .decodeList<TripRow>()
                .map { it.toDomain(now) }
            val catches = client.postgrest.from("catch_entries")
                .select()
                .decodeList<CatchEntryRow>()
                .map { it.toDomain(now) }
            val expenses = client.postgrest.from("expenses")
                .select()
                .decodeList<ExpenseRow>()
                .map { it.toDomain(now) }
            val sales = client.postgrest.from("sales")
                .select()
                .decodeList<SaleRow>()
                .map { it.toDomain(now) }
            AppResult.Success(
                RemoteSnapshot(
                    profile = profile,
                    business = business,
                    vessels = vessels,
                    trips = trips,
                    catches = catches,
                    expenses = expenses,
                    sales = sales,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppResult.Failure(mapRemoteError(throwable))
        }
    }

    private suspend inline fun <reified Row : Any, T> insertWithIdempotent(
        table: String,
        payload: JsonObject,
        id: String,
        crossinline toDomain: (Row) -> T,
        crossinline matches: (T) -> Boolean,
    ): AppResult<RemoteWriteResult<T>> {
        return try {
            val row = client.postgrest.from(table)
                .insert(payload) { select() }
                .decodeSingle<Row>()
            AppResult.Success(RemoteWriteResult.Applied(toDomain(row)))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            if (!isDuplicateKey(throwable)) {
                return AppResult.Failure(mapRemoteError(throwable))
            }
            try {
                val existing = fetchOne(table, id, toDomain)
                AppResult.Success(
                    if (existing != null && matches(existing)) {
                        RemoteWriteResult.Applied(existing)
                    } else {
                        RemoteWriteResult.Conflict(existing)
                    },
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (lookupError: Throwable) {
                AppResult.Failure(mapRemoteError(lookupError))
            }
        }
    }

    private suspend inline fun <reified Row : Any, T> updateWithExpected(
        table: String,
        payload: JsonObject,
        id: String,
        expectedRemoteUpdatedAt: Long?,
        crossinline toDomain: (Row) -> T,
        crossinline matches: (T) -> Boolean,
    ): AppResult<RemoteWriteResult<T>> {
        return try {
            val rows = client.postgrest.from(table)
                .update(payload) {
                    select()
                    filter {
                        eq("id", id)
                        if (expectedRemoteUpdatedAt != null) {
                            gte("updated_at", formatTimestamp(expectedRemoteUpdatedAt))
                            lt("updated_at", formatTimestamp(expectedRemoteUpdatedAt + 1L))
                        }
                    }
                }
                .decodeList<Row>()
            val updated = rows.firstOrNull()
            if (updated != null) {
                AppResult.Success(RemoteWriteResult.Applied(toDomain(updated)))
            } else {
                val existing = fetchOne(table, id, toDomain)
                AppResult.Success(
                    if (existing != null && matches(existing)) {
                        RemoteWriteResult.Applied(existing)
                    } else {
                        RemoteWriteResult.Conflict(existing)
                    },
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppResult.Failure(mapRemoteError(throwable))
        }
    }

    private suspend inline fun <reified Row : Any, T> fetchOne(
        table: String,
        id: String,
        crossinline toDomain: (Row) -> T,
    ): T? = client.postgrest.from(table)
        .select { filter { eq("id", id) } }
        .decodeList<Row>()
        .firstOrNull()
        ?.let(toDomain)

    private fun isDuplicateKey(throwable: Throwable): Boolean =
        throwable is RestException &&
            (throwable.statusCode == 409 || throwable.error == "23505")

    private fun mapRemoteError(throwable: Throwable): AppError = when (throwable) {
        is HttpRequestTimeoutException,
        is HttpRequestException,
        is IOException,
        -> AppError.Sync(SyncErrorCode.NETWORK)

        is RestException -> when {
            throwable.statusCode == 401 || throwable.error == "28000" ->
                AppError.Sync(SyncErrorCode.AUTH)

            throwable.statusCode == 403 ||
                throwable.error == "42501" ||
                throwable.message.orEmpty().contains("row-level security", ignoreCase = true) ->
                AppError.Sync(SyncErrorCode.FORBIDDEN)

            throwable.statusCode == 400 ||
                throwable.statusCode == 422 ||
                throwable.error in setOf("23514", "23503", "23505", "22023") ->
                AppError.Sync(SyncErrorCode.VALIDATION)

            else -> AppError.Sync(SyncErrorCode.UNKNOWN)
        }

        else -> AppError.Sync(SyncErrorCode.UNKNOWN)
    }

    private fun matchesTripBase(remote: Trip, local: Trip): Boolean =
        remote.businessId == local.businessId &&
            remote.tripReference == local.tripReference &&
            remote.vesselId == local.vesselId &&
            remote.captainId == local.captainId &&
            remote.captainNameSnapshot == local.captainNameSnapshot &&
            remote.departureAt == local.departureAt &&
            remote.returnAt == local.returnAt &&
            remote.generalArea == local.generalArea &&
            remote.notes == local.notes &&
            remote.deletedAt == null

    private fun matchesTripMetadata(remote: Trip, local: Trip): Boolean =
        remote.vesselId == local.vesselId &&
            remote.departureAt == local.departureAt &&
            remote.returnAt == local.returnAt &&
            remote.generalArea == local.generalArea &&
            remote.notes == local.notes &&
            remote.deletedAt == null

    private fun matchesCatch(remote: CatchEntry, local: CatchEntry): Boolean =
        remote.species == local.species &&
            remote.weightGrams == local.weightGrams &&
            remote.qualityGrade == local.qualityGrade &&
            remote.notes == local.notes &&
            remote.deletedAt == local.deletedAt

    private fun matchesExpense(remote: Expense, local: Expense): Boolean =
        remote.category == local.category &&
            remote.amountMinor == local.amountMinor &&
            remote.note == local.note &&
            remote.incurredAt == local.incurredAt &&
            remote.deletedAt == local.deletedAt

    private fun matchesSale(remote: Sale, local: Sale): Boolean =
        remote.species == local.species &&
            remote.weightGrams == local.weightGrams &&
            remote.buyerName == local.buyerName &&
            remote.totalAmountMinor == local.totalAmountMinor &&
            remote.soldAt == local.soldAt &&
            remote.deletedAt == local.deletedAt

    private fun JsonObjectBuilder.putNullable(key: String, value: String?) {
        if (value == null) put(key, JsonNull) else put(key, JsonPrimitive(value))
    }

    private fun formatTimestamp(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).toString()
}

private fun parseTimestamp(value: String): Long? =
    runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }
        .recoverCatching { Instant.parse(value).toEpochMilli() }
        .getOrNull()

// ---------------------------------------------------------------------------
// PostgREST row DTOs (snake_case remote columns)
// ---------------------------------------------------------------------------

@Serializable
private data class ProfileRow(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val phone: String? = null,
    @SerialName("business_id") val businessId: String? = null,
    val role: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
) {
    fun toDomain(now: Long): UserProfile = UserProfile(
        id = id,
        fullName = fullName,
        phone = phone,
        businessId = businessId,
        role = role?.let { runCatching { UserRole.valueOf(it) }.getOrNull() },
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )
}

@Serializable
private data class BusinessRow(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val name: String,
    @SerialName("currency_code") val currencyCode: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
) {
    fun toDomain(now: Long): Business = Business(
        id = id,
        ownerId = ownerId,
        name = name,
        currencyCode = currencyCode,
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )
}

@Serializable
private data class VesselRow(
    val id: String,
    @SerialName("business_id") val businessId: String,
    val name: String,
    @SerialName("registration_number") val registrationNumber: String? = null,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(now: Long): Vessel = Vessel(
        id = id,
        businessId = businessId,
        name = name,
        registrationNumber = registrationNumber,
        notes = notes,
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt?.let(::parseTimestamp),
    )
}

@Serializable
private data class TripRow(
    val id: String,
    @SerialName("business_id") val businessId: String,
    @SerialName("trip_reference") val tripReference: String,
    @SerialName("vessel_id") val vesselId: String,
    @SerialName("captain_id") val captainId: String? = null,
    @SerialName("captain_name_snapshot") val captainNameSnapshot: String,
    val status: String,
    @SerialName("departure_at") val departureAt: String,
    @SerialName("return_at") val returnAt: String? = null,
    @SerialName("general_area") val generalArea: String? = null,
    val notes: String? = null,
    @SerialName("submitted_at") val submittedAt: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(now: Long): Trip = Trip(
        id = id,
        businessId = businessId,
        tripReference = tripReference,
        vesselId = vesselId,
        captainId = captainId,
        captainNameSnapshot = captainNameSnapshot,
        status = TripStatus.valueOf(status),
        departureAt = parseTimestamp(departureAt) ?: now,
        returnAt = returnAt?.let(::parseTimestamp),
        generalArea = generalArea,
        notes = notes,
        submittedAt = submittedAt?.let(::parseTimestamp),
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt?.let(::parseTimestamp),
    )
}

@Serializable
private data class CatchEntryRow(
    val id: String,
    @SerialName("business_id") val businessId: String,
    @SerialName("trip_id") val tripId: String,
    val species: String,
    @SerialName("weight_grams") val weightGrams: Long,
    @SerialName("quality_grade") val qualityGrade: String? = null,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(now: Long): CatchEntry = CatchEntry(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = species,
        weightGrams = weightGrams,
        qualityGrade = qualityGrade,
        notes = notes,
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt?.let(::parseTimestamp),
    )
}

@Serializable
private data class ExpenseRow(
    val id: String,
    @SerialName("business_id") val businessId: String,
    @SerialName("trip_id") val tripId: String,
    val category: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val note: String? = null,
    @SerialName("incurred_at") val incurredAt: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(now: Long): Expense = Expense(
        id = id,
        businessId = businessId,
        tripId = tripId,
        category = ExpenseCategory.valueOf(category),
        amountMinor = amountMinor,
        note = note,
        incurredAt = parseTimestamp(incurredAt) ?: now,
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt?.let(::parseTimestamp),
    )
}

@Serializable
private data class SaleRow(
    val id: String,
    @SerialName("business_id") val businessId: String,
    @SerialName("trip_id") val tripId: String,
    val species: String,
    @SerialName("weight_grams") val weightGrams: Long,
    @SerialName("buyer_name") val buyerName: String? = null,
    @SerialName("total_amount_minor") val totalAmountMinor: Long,
    @SerialName("sold_at") val soldAt: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(now: Long): Sale = Sale(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = species,
        weightGrams = weightGrams,
        buyerName = buyerName,
        totalAmountMinor = totalAmountMinor,
        soldAt = parseTimestamp(soldAt) ?: now,
        createdAt = parseTimestamp(createdAt) ?: now,
        localUpdatedAt = now,
        remoteUpdatedAt = parseTimestamp(updatedAt),
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt?.let(::parseTimestamp),
    )
}
