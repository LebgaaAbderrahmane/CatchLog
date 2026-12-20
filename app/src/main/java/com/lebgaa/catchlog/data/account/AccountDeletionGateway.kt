package com.lebgaa.catchlog.data.account

import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException

/** Invokes the secured server-side account deletion Edge Function with the caller JWT. */
interface AccountDeletionGateway {
    suspend fun deleteAccount(): AppResult<Unit>
}

class UnconfiguredAccountDeletionGateway : AccountDeletionGateway {
    override suspend fun deleteAccount(): AppResult<Unit> =
        AppResult.Failure(AppError.NetworkRequired)
}

class SupabaseAccountDeletionGateway(
    private val client: SupabaseClient,
    private val httpClient: HttpClient = HttpClient(Android),
    private val baseUrl: String = "",
    private val publishableKey: String = "",
) : AccountDeletionGateway {

    override suspend fun deleteAccount(): AppResult<Unit> {
        val token = client.auth.currentSessionOrNull()?.accessToken
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        val url = baseUrl.trim().trimEnd('/')
        if (url.isEmpty() || publishableKey.isBlank()) {
            return AppResult.Failure(AppError.NetworkRequired)
        }
        return try {
            val response = httpClient.post("$url/functions/v1/delete-account") {
                header("apikey", publishableKey)
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            when (response.status.value) {
                in 200..299 -> AppResult.Success(Unit)
                401 -> AppResult.Failure(AppError.AuthenticationRequired)
                403, 409 -> AppResult.Failure(AppError.PermissionDenied)
                else -> AppResult.Failure(AppError.Unexpected)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            AppResult.Failure(AppError.NetworkRequired)
        }
    }
}
