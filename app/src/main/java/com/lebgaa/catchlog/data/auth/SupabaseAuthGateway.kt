package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SupabaseAuthGateway(
    private val client: SupabaseClient,
) : AuthGateway {

    override fun observeSession(): Flow<AuthSessionSnapshot> =
        client.auth.sessionStatus.map { status ->
            when (status) {
                SessionStatus.Initializing -> AuthSessionSnapshot.Loading
                is SessionStatus.Authenticated -> {
                    val user = status.session.user
                    if (user?.id != null) {
                        AuthSessionSnapshot.SignedIn(user.id, user.email.orEmpty())
                    } else {
                        AuthSessionSnapshot.SignedOut
                    }
                }

                is SessionStatus.NotAuthenticated -> AuthSessionSnapshot.SignedOut
                is SessionStatus.RefreshFailure -> AuthSessionSnapshot.RefreshFailed
            }
        }.distinctUntilChanged()

    override suspend fun signUpEmail(email: String, password: String): AppResult<AuthSignUpOutcome> =
        safeCall {
            val user = client.auth.signUpWith(Email) {
                this.email = email
                this.password = password
            }
            val session = client.auth.currentSessionOrNull()
            val sessionUser = session?.user
            if (sessionUser?.id != null) {
                AppResult.Success(
                    AuthSignUpOutcome.SignedIn(
                        SignedInUser(sessionUser.id!!, sessionUser.email ?: email),
                    ),
                )
            } else {
                AppResult.Success(
                    AuthSignUpOutcome.ConfirmationRequired(user?.email ?: email),
                )
            }
        }

    override suspend fun signInEmail(email: String, password: String): AppResult<SignedInUser> =
        safeCall {
            client.auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
            val user = client.auth.currentSessionOrNull()?.user
            if (user?.id == null) {
                AppResult.Failure(AppError.AuthenticationRequired)
            } else {
                AppResult.Success(SignedInUser(user.id!!, user.email ?: email))
            }
        }

    override suspend fun registerOwner(
        fullName: String,
        businessName: String,
        currencyCode: String,
    ): AppResult<RemoteAccount> = safeCall {
        val response = client.postgrest.rpc(
            "register_owner",
            buildJsonObject {
                put("p_full_name", fullName)
                put("p_business_name", businessName)
                put("p_currency_code", currencyCode)
            },
        ).decodeAs<RegistrationResponseDto>()
        AppResult.Success(response.toRemoteAccount())
    }

    override suspend fun registerCaptain(
        fullName: String,
        inviteCode: String,
    ): AppResult<RemoteAccount> = safeCall {
        val response = client.postgrest.rpc(
            "register_captain",
            buildJsonObject {
                put("p_full_name", fullName)
                put("p_invite_code", inviteCode)
            },
        ).decodeAs<RegistrationResponseDto>()
        AppResult.Success(response.toRemoteAccount())
    }

    override suspend fun fetchAccount(userId: String): AppResult<RemoteAccount?> = safeCall {
        val profile = client.postgrest.from("profiles")
            .select { filter { eq("id", userId) } }
            .decodeSingleOrNull<RemoteProfile>()
            ?: return@safeCall AppResult.Success(null)
        val business = profile.businessId?.let { businessId ->
            client.postgrest.from("businesses")
                .select { filter { eq("id", businessId) } }
                .decodeSingleOrNull<RemoteBusiness>()
        }
        AppResult.Success(RemoteAccount(profile = profile, business = business))
    }

    override suspend fun updateProfile(
        userId: String,
        fullName: String,
        phone: String?,
    ): AppResult<RemoteProfile?> = safeCall {
        val updated = client.postgrest.from("profiles").update({
            set("full_name", fullName)
            if (phone == null) {
                setToNull("phone")
            } else {
                set("phone", phone)
            }
        }) {
            filter { eq("id", userId) }
            select()
        }.decodeSingleOrNull<RemoteProfile>()
        AppResult.Success(updated)
    }

    override suspend fun updatePassword(
        email: String,
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit> = safeCall {
        // Re-check the current password before applying the change when Supabase requires it.
        client.auth.signInWith(Email) {
            this.email = email
            this.password = currentPassword
        }
        client.auth.updateUser {
            password = newPassword
        }
        AppResult.Success(Unit)
    }

    override suspend fun signOutLocal() {
        try {
            client.auth.signOut(SignOutScope.LOCAL)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            try {
                client.auth.clearSession()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // Local in-memory state is still cleared by the repository.
            }
        }
    }

    private suspend fun <T> safeCall(block: suspend () -> AppResult<T>): AppResult<T> =
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Exception) {
            AppResult.Failure(AuthErrorMapper.mapException(throwable))
        }
}
