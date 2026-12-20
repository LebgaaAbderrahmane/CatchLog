package com.lebgaa.catchlog.data.business

import com.lebgaa.catchlog.data.auth.AuthErrorMapper
import com.lebgaa.catchlog.domain.model.CaptainInvite
import com.lebgaa.catchlog.domain.result.AppResult
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import java.time.OffsetDateTime

interface InviteGateway {
    suspend fun createCaptainInvite(): AppResult<CaptainInvite>
}

@Serializable
private data class CaptainInviteResponseDto(
    val id: String,
    @SerialName("business_id") val businessId: String,
    val code: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("used_at") val usedAt: String? = null,
    @SerialName("used_by") val usedBy: String? = null,
)

class SupabaseInviteGateway(
    private val client: SupabaseClient,
    private val clock: () -> Long = System::currentTimeMillis,
) : InviteGateway {
    override suspend fun createCaptainInvite(): AppResult<CaptainInvite> =
        try {
            val dto = client.postgrest.rpc(
                "create_captain_invite",
                buildJsonObject { },
            ).decodeAs<CaptainInviteResponseDto>()
            AppResult.Success(
                CaptainInvite(
                    id = dto.id,
                    businessId = dto.businessId,
                    code = dto.code,
                    expiresAt = parseTimestamp(dto.expiresAt),
                    usedAt = dto.usedAt?.let(::parseTimestamp),
                    usedBy = dto.usedBy,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Exception) {
            AppResult.Failure(AuthErrorMapper.mapException(throwable))
        }

    private fun parseTimestamp(value: String): Long =
        runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }
            .getOrDefault(clock())
}

class UnconfiguredInviteGateway : InviteGateway {
    override suspend fun createCaptainInvite(): AppResult<CaptainInvite> =
        AppResult.Failure(com.lebgaa.catchlog.domain.result.AppError.NetworkRequired)
}
