package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import java.time.Instant
import java.time.OffsetDateTime

object AuthCacheMapper {

    fun parseRemoteTimestamp(value: String, fallback: Long): Long =
        runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(value).toEpochMilli() }
            .getOrDefault(fallback)

    fun parseRole(value: String?): UserRole? = when (value) {
        UserRole.OWNER.name -> UserRole.OWNER
        UserRole.CAPTAIN.name -> UserRole.CAPTAIN
        else -> null
    }

    fun toProfile(remote: RemoteProfile, now: Long): UserProfile {
        val createdAt = parseRemoteTimestamp(remote.createdAt, now)
        val remoteUpdatedAt = parseRemoteTimestamp(remote.updatedAt, createdAt)
        return UserProfile(
            id = remote.id,
            fullName = remote.fullName.trim(),
            phone = remote.phone?.trim()?.takeIf { it.isNotEmpty() },
            businessId = remote.businessId,
            role = parseRole(remote.role),
            createdAt = createdAt,
            localUpdatedAt = now,
            remoteUpdatedAt = remoteUpdatedAt,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
    }

    fun toBusiness(remote: RemoteBusiness, now: Long): Business {
        val createdAt = parseRemoteTimestamp(remote.createdAt, now)
        val remoteUpdatedAt = parseRemoteTimestamp(remote.updatedAt, createdAt)
        return Business(
            id = remote.id,
            ownerId = remote.ownerId,
            name = remote.name.trim(),
            currencyCode = remote.currencyCode.trim().uppercase(),
            createdAt = createdAt,
            localUpdatedAt = now,
            remoteUpdatedAt = remoteUpdatedAt,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
    }
}
