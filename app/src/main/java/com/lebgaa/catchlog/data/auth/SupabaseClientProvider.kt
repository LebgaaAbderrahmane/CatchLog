package com.lebgaa.catchlog.data.auth

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest

/**
 * Creates the single Supabase client from public BuildConfig settings.
 * Empty values are valid only for the placeholder build and return null.
 * Logging is disabled so tokens, passwords, and request payloads never reach logcat.
 */
class SupabaseClientProvider(
    url: String,
    publishableKey: String,
) {
    private val normalizedUrl = url.trim().trimEnd('/')
    private val normalizedKey = publishableKey.trim()

    val isConfigured: Boolean = normalizedUrl.isNotEmpty() && normalizedKey.isNotEmpty()

    val client: SupabaseClient? by lazy {
        if (isConfigured) {
            createSupabaseClient(normalizedUrl, normalizedKey) {
                defaultLogLevel = LogLevel.NONE
                install(Auth) {
                    alwaysAutoRefresh = true
                    autoLoadFromStorage = true
                    autoSaveToStorage = true
                    sessionManager = SettingsSessionManager()
                    enableLifecycleCallbacks = false
                }
                install(Postgrest)
            }
        } else {
            null
        }
    }
}
