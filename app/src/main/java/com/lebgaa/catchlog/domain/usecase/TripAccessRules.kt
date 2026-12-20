package com.lebgaa.catchlog.domain.usecase

import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.TripOperation

/**
 * Pure trip access/status rules. The repository repeats these checks inside
 * transactions; the backend repeats them through RLS/RPCs later.
 */
object TripAccessRules {
    fun isReadable(membership: ActiveMembership, trip: Trip): Boolean {
        if (trip.deletedAt != null) return false
        if (trip.businessId != membership.businessId) return false
        return when (membership.role) {
            UserRole.OWNER -> true
            UserRole.CAPTAIN -> trip.captainId == membership.userId
        }
    }

    fun isCaptainWriter(membership: ActiveMembership, trip: Trip): Boolean =
        membership.role == UserRole.CAPTAIN &&
            trip.deletedAt == null &&
            trip.businessId == membership.businessId &&
            trip.captainId == membership.userId

    fun mutationAccessError(
        membership: ActiveMembership,
        trip: Trip?,
        operation: TripOperation,
    ): AppError? {
        if (membership.role != UserRole.CAPTAIN) return AppError.PermissionDenied
        if (trip == null || !isCaptainWriter(membership, trip)) return AppError.NotFound
        return when (operation) {
            TripOperation.EDIT_TRIP,
            TripOperation.ADD_CATCH,
            TripOperation.EDIT_CATCH,
            TripOperation.DELETE_CATCH,
            TripOperation.ADD_EXPENSE,
            TripOperation.EDIT_EXPENSE,
            TripOperation.DELETE_EXPENSE,
            TripOperation.ADD_SALE,
            TripOperation.EDIT_SALE,
            TripOperation.DELETE_SALE,
            -> if (trip.status.isEditableStatus()) null
            else AppError.InvalidTripState(trip.status, operation)

            TripOperation.DELETE_TRIP ->
                if (trip.status == TripStatus.DRAFT) null
                else AppError.InvalidTripState(trip.status, operation)

            TripOperation.START_TRIP ->
                if (trip.status == TripStatus.DRAFT) null
                else AppError.InvalidTripState(trip.status, operation)

            TripOperation.SUBMIT_TRIP ->
                if (trip.status == TripStatus.ACTIVE) null
                else AppError.InvalidTripState(trip.status, operation)
        }
    }

    private fun TripStatus.isEditableStatus(): Boolean =
        this == TripStatus.DRAFT || this == TripStatus.ACTIVE
}
