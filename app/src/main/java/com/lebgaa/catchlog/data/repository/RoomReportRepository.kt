package com.lebgaa.catchlog.data.repository

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.common.TransactionRunner
import com.lebgaa.catchlog.domain.common.runRepositoryResult
import com.lebgaa.catchlog.domain.finance.TripFinancialAggregates
import com.lebgaa.catchlog.domain.finance.TripFinancialCalculator
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripReportSnapshot
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.usecase.TripAccessRules
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalCoroutinesApi::class)
class RoomReportRepository(
    private val database: CatchLogDatabase,
    private val membershipProvider: MembershipProvider,
    private val transactionRunner: TransactionRunner,
) : ReportRepository {
    private val tripDao get() = database.tripDao()
    private val vesselDao get() = database.vesselDao()
    private val businessDao get() = database.businessDao()
    private val catchEntryDao get() = database.catchEntryDao()
    private val expenseDao get() = database.expenseDao()
    private val saleDao get() = database.saleDao()

    override fun observeTripSummary(tripId: String): Flow<TripFinancialSummary> =
        membershipProvider.observeMembership().flatMapLatest { membership ->
            if (membership == null) {
                flowOf(emptySummary(tripId, currencyCode = ""))
            } else {
                combine(
                    tripDao.observeActiveById(tripId),
                    catchEntryDao.observeAggregate(tripId),
                    expenseDao.observeAggregate(tripId),
                    saleDao.observeAggregate(tripId),
                    businessDao.observeById(membership.businessId),
                ) { tripEntity, catchAggregate, expenseAggregate, saleAggregate, businessEntity ->
                    val trip = tripEntity?.toDomain()
                    val currencyCode = businessEntity?.currencyCode.orEmpty()
                    if (trip == null || !TripAccessRules.isReadable(membership, trip)) {
                        emptySummary(tripId, currencyCode)
                    } else {
                        TripFinancialCalculator.fromAggregates(
                            tripId = tripId,
                            currencyCode = currencyCode,
                            aggregates = TripFinancialAggregates(
                                catchCount = catchAggregate.catchCount,
                                totalCatchWeightGrams = catchAggregate.totalWeightGrams,
                                expenseCount = expenseAggregate.expenseCount,
                                totalOperatingCostMinor = expenseAggregate.totalAmountMinor,
                                saleCount = saleAggregate.saleCount,
                                totalRevenueMinor = saleAggregate.totalAmountMinor,
                            ),
                        )
                    }
                }
            }
        }

    override suspend fun getTripReportSnapshot(tripId: String): AppResult<TripReportSnapshot> =
        runRepositoryResult {
            val membership = membershipProvider.currentMembership()
                ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)

            transactionRunner.runInTransaction<AppResult<TripReportSnapshot>> {
                val trip = tripDao.getById(tripId)?.toDomain()
                if (trip == null || !TripAccessRules.isReadable(membership, trip)) {
                    return@runInTransaction AppResult.Failure(AppError.NotFound)
                }
                val business = businessDao.getById(membership.businessId)
                    ?: return@runInTransaction AppResult.Failure(AppError.NotFound)

                val entries = TripEntries(
                    catches = catchEntryDao.getActiveByTrip(tripId).map { it.toDomain() },
                    expenses = expenseDao.getActiveByTrip(tripId).map { it.toDomain() },
                    sales = saleDao.getActiveByTrip(tripId).map { it.toDomain() },
                )
                val summary = TripFinancialCalculator.fromEntries(
                    tripId = tripId,
                    currencyCode = business.currencyCode,
                    entries = entries,
                )
                val vesselName = vesselDao.getById(trip.vesselId)?.name
                AppResult.Success(
                    TripReportSnapshot(
                        trip = trip,
                        vesselName = vesselName,
                        entries = entries,
                        summary = summary,
                    ),
                )
            }
        }

    private fun emptySummary(
        tripId: String,
        currencyCode: String,
    ): TripFinancialSummary = TripFinancialSummary(
        tripId = tripId,
        currencyCode = currencyCode,
        totalRevenueMinor = 0L,
        totalOperatingCostMinor = 0L,
        estimatedResultMinor = 0L,
        catchCount = 0,
        expenseCount = 0,
        saleCount = 0,
        totalCatchWeightGrams = 0L,
    )
}
