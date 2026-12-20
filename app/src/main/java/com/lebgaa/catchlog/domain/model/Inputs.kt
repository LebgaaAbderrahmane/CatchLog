package com.lebgaa.catchlog.domain.model

data class OwnerRegistrationInput(
    val fullName: String,
    val email: String,
    val password: String,
    val businessName: String,
    val currencyCode: String,
)

data class CaptainRegistrationInput(
    val fullName: String,
    val email: String,
    val password: String,
    val inviteCode: String,
)

data class ProfileUpdateInput(
    val fullName: String,
    val phone: String?,
)

data class DeleteAccountInput(
    val confirmationEmail: String,
)

data class VesselInput(
    val name: String,
    val registrationNumber: String?,
    val notes: String?,
)

data class TripInput(
    val vesselId: String,
    val departureAt: Long,
    val returnAt: Long?,
    val generalArea: String?,
    val notes: String?,
)

data class TripQuery(
    val search: String = "",
    val status: TripStatus? = null,
    val departureFrom: Long? = null,
    val departureTo: Long? = null,
    val vesselId: String? = null,
    val sort: TripSort = TripSort.DEPARTURE_NEWEST,
)

data class CatchInput(
    val species: String,
    val weightGrams: Long,
    val qualityGrade: String?,
    val notes: String?,
)

data class ExpenseInput(
    val category: ExpenseCategory,
    val amountMinor: Long,
    val note: String?,
    val incurredAt: Long,
)

data class SaleInput(
    val species: String,
    val weightGrams: Long,
    val buyerName: String?,
    val totalAmountMinor: Long,
    val soldAt: Long,
)
