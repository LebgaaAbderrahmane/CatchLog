package com.lebgaa.catchlog.domain

import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.usecase.TripAccessRules
import com.lebgaa.catchlog.domain.validation.TripValidationResult
import com.lebgaa.catchlog.domain.validation.TripValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripRulesTest {
    private fun membership(
        role: UserRole = UserRole.CAPTAIN,
        userId: String = "captain-1",
        businessId: String = "business-1",
    ) = ActiveMembership(userId = userId, businessId = businessId, role = role)

    private fun trip(
        status: TripStatus = TripStatus.DRAFT,
        captainId: String? = "captain-1",
        businessId: String = "business-1",
        departureAt: Long = 100_000L,
        returnAt: Long? = null,
        deletedAt: Long? = null,
    ) = Trip(
        id = "trip-1",
        businessId = businessId,
        tripReference = "TR-19700102-TRIP01",
        vesselId = "vessel-1",
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = departureAt,
        returnAt = returnAt,
        generalArea = null,
        notes = null,
        submittedAt = null,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    @Test
    fun validInputIsTrimmedAndBlankOptionalFieldsBecomeNull() {
        val result = TripValidator.validate(
            TripInput(
                vesselId = "  vessel-1  ",
                departureAt = 100_000L,
                returnAt = 200_000L,
                generalArea = "  North  ",
                notes = "   ",
            ),
        )
        val valid = result as TripValidationResult.Valid
        assertEquals("vessel-1", valid.input.vesselId)
        assertEquals("North", valid.input.generalArea)
        assertNull(valid.input.notes)
    }

    @Test
    fun inputValidationRejectsRequiredFieldsRangesAndLimits() {
        val earlyReturn = TripValidator.validate(
            TripInput(
                vesselId = " ",
                departureAt = 200_000L,
                returnAt = 100_000L,
                generalArea = "a".repeat(121),
                notes = "b".repeat(1001),
            ),
        ) as TripValidationResult.Invalid
        assertEquals(
            listOf(
                FieldError("vesselId", ValidationCode.REQUIRED),
                FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE),
                FieldError("generalArea", ValidationCode.TOO_LONG),
                FieldError("notes", ValidationCode.TOO_LONG),
            ),
            earlyReturn.errors,
        )

        val zeroDeparture = TripValidator.validate(TripInput("vessel-1", 0L, null, null, null))
            as TripValidationResult.Invalid
        assertEquals(listOf(FieldError("departureAt", ValidationCode.OUT_OF_RANGE)), zeroDeparture.errors)
    }

    @Test
    fun storedTripValidationReportsVesselCaptainTimestampAndDateErrors() {
        val errors = TripValidator.validateStoredTrip(
            trip = trip(captainId = null, departureAt = 100_000L, returnAt = 50_000L),
            vesselIsActiveInBusiness = false,
        )
        assertEquals(
            listOf(
                FieldError("vesselId", ValidationCode.INVALID_FORMAT),
                FieldError("captainId", ValidationCode.REQUIRED),
                FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE),
            ),
            errors,
        )

        val zeroTimestamp = TripValidator.validateStoredTrip(
            trip = trip(departureAt = 0L),
            vesselIsActiveInBusiness = true,
        )
        assertEquals(listOf(FieldError("departureAt", ValidationCode.OUT_OF_RANGE)), zeroTimestamp)
        assertTrue(
            TripValidator.validateStoredTrip(
                trip = trip(),
                vesselIsActiveInBusiness = true,
            ).isEmpty(),
        )
    }

    @Test
    fun submissionRequiresAtLeastOneCatchAndOneSale() {
        assertEquals(
            listOf(
                FieldError("catches", ValidationCode.REQUIRED),
                FieldError("sales", ValidationCode.REQUIRED),
            ),
            TripValidator.validateSubmissionEntries(catchCount = 0, saleCount = 0),
        )
        assertEquals(
            listOf(FieldError("sales", ValidationCode.REQUIRED)),
            TripValidator.validateSubmissionEntries(catchCount = 1, saleCount = 0),
        )
        assertTrue(TripValidator.validateSubmissionEntries(catchCount = 1, saleCount = 1).isEmpty())
    }

    @Test
    fun readScopeRespectsRoleOwnershipBusinessAndTombstones() {
        val owner = membership(role = UserRole.OWNER, userId = "owner-1")
        val captain = membership(userId = "captain-1")
        val anotherCaptain = membership(userId = "captain-2")
        val otherBusinessOwner = membership(role = UserRole.OWNER, userId = "owner-2", businessId = "business-2")

        val draft = trip()

        assertTrue(TripAccessRules.isReadable(owner, draft))
        assertTrue(TripAccessRules.isReadable(captain, draft))
        assertFalse(TripAccessRules.isReadable(anotherCaptain, draft))
        assertFalse(TripAccessRules.isReadable(otherBusinessOwner, draft))
        assertFalse(TripAccessRules.isReadable(owner, trip(deletedAt = 50L)))
    }

    @Test
    fun mutationRulesCoverActorsAndEveryTripTransition() {
        val owner = membership(role = UserRole.OWNER, userId = "owner-1")
        val captain = membership()
        val anotherCaptain = membership(userId = "captain-2")

        val draft = trip(status = TripStatus.DRAFT)
        val active = trip(status = TripStatus.ACTIVE)
        val submitted = trip(status = TripStatus.SUBMITTED)

        assertEquals(
            AppError.PermissionDenied,
            TripAccessRules.mutationAccessError(owner, draft, TripOperation.EDIT_TRIP),
        )
        assertEquals(
            AppError.PermissionDenied,
            TripAccessRules.mutationAccessError(owner, draft, TripOperation.DELETE_TRIP),
        )
        assertEquals(
            AppError.PermissionDenied,
            TripAccessRules.mutationAccessError(owner, active, TripOperation.SUBMIT_TRIP),
        )
        assertEquals(
            AppError.NotFound,
            TripAccessRules.mutationAccessError(anotherCaptain, draft, TripOperation.EDIT_TRIP),
        )
        assertEquals(
            AppError.NotFound,
            TripAccessRules.mutationAccessError(captain, null, TripOperation.START_TRIP),
        )
        assertEquals(
            AppError.NotFound,
            TripAccessRules.mutationAccessError(captain, trip(deletedAt = 50L), TripOperation.DELETE_TRIP),
        )

        assertNull(TripAccessRules.mutationAccessError(captain, draft, TripOperation.EDIT_TRIP))
        assertNull(TripAccessRules.mutationAccessError(captain, draft, TripOperation.DELETE_TRIP))
        assertNull(TripAccessRules.mutationAccessError(captain, draft, TripOperation.START_TRIP))
        assertNull(TripAccessRules.mutationAccessError(captain, draft, TripOperation.ADD_CATCH))
        assertEquals(
            AppError.InvalidTripState(TripStatus.DRAFT, TripOperation.SUBMIT_TRIP),
            TripAccessRules.mutationAccessError(captain, draft, TripOperation.SUBMIT_TRIP),
        )

        assertNull(TripAccessRules.mutationAccessError(captain, active, TripOperation.EDIT_TRIP))
        assertNull(TripAccessRules.mutationAccessError(captain, active, TripOperation.SUBMIT_TRIP))
        assertNull(TripAccessRules.mutationAccessError(captain, active, TripOperation.DELETE_CATCH))
        assertEquals(
            AppError.InvalidTripState(TripStatus.ACTIVE, TripOperation.DELETE_TRIP),
            TripAccessRules.mutationAccessError(captain, active, TripOperation.DELETE_TRIP),
        )
        assertEquals(
            AppError.InvalidTripState(TripStatus.ACTIVE, TripOperation.START_TRIP),
            TripAccessRules.mutationAccessError(captain, active, TripOperation.START_TRIP),
        )

        assertEquals(
            AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_TRIP),
            TripAccessRules.mutationAccessError(captain, submitted, TripOperation.EDIT_TRIP),
        )
        assertEquals(
            AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.DELETE_TRIP),
            TripAccessRules.mutationAccessError(captain, submitted, TripOperation.DELETE_TRIP),
        )
        assertEquals(
            AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.START_TRIP),
            TripAccessRules.mutationAccessError(captain, submitted, TripOperation.START_TRIP),
        )
        assertEquals(
            AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.SUBMIT_TRIP),
            TripAccessRules.mutationAccessError(captain, submitted, TripOperation.SUBMIT_TRIP),
        )
    }
}
