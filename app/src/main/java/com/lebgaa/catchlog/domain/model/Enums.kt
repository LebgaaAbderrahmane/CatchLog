package com.lebgaa.catchlog.domain.model

enum class UserRole { OWNER, CAPTAIN }

enum class TripStatus { DRAFT, ACTIVE, SUBMITTED }

enum class TripSort { DEPARTURE_NEWEST, DEPARTURE_OLDEST, RECENTLY_UPDATED }

enum class ExpenseCategory { FUEL, BAIT, ICE, OTHER }

enum class SyncState {
    CLEAN,
    PENDING,
    SYNCING,
    ERROR,
    CONFLICT,
}

enum class SyncErrorCode {
    NETWORK,
    AUTH,
    FORBIDDEN,
    VALIDATION,
    CONFLICT,
    UNKNOWN,
}

enum class ConflictResolution { KEEP_LOCAL, USE_SERVER }
