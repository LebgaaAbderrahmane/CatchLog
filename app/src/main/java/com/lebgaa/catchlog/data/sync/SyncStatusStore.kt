package com.lebgaa.catchlog.data.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Persists UI-only last successful sync time. It is never read by pull/push logic
 * and never acts as a cursor, filter, or pagination marker.
 */
interface SyncStatusStore {
    val lastSuccessfulSyncAt: Flow<Long?>
    suspend fun setLastSuccessfulSyncAt(completedAt: Long)
    suspend fun clearLastSuccessfulSyncAt()
}

private val Context.syncStatusPreferences: DataStore<Preferences> by preferencesDataStore(
    name = "catchlog_sync_status",
)

class DataStoreSyncStatusStore(context: Context) : SyncStatusStore {
    private val dataStore = context.applicationContext.syncStatusPreferences

    override val lastSuccessfulSyncAt: Flow<Long?> =
        dataStore.data.map { preferences -> preferences[KEY_LAST_SUCCESSFUL_SYNC_AT] }

    override suspend fun setLastSuccessfulSyncAt(completedAt: Long) {
        dataStore.edit { preferences ->
            preferences[KEY_LAST_SUCCESSFUL_SYNC_AT] = completedAt
        }
    }

    override suspend fun clearLastSuccessfulSyncAt() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_LAST_SUCCESSFUL_SYNC_AT)
        }
    }

    private companion object {
        val KEY_LAST_SUCCESSFUL_SYNC_AT = longPreferencesKey("last_successful_sync_at")
    }
}

/** In-memory implementation for deterministic tests and previews. */
class InMemorySyncStatusStore(initial: Long? = null) : SyncStatusStore {
    private val state = MutableStateFlow(initial)
    override val lastSuccessfulSyncAt: Flow<Long?> = state

    override suspend fun setLastSuccessfulSyncAt(completedAt: Long) {
        state.value = completedAt
    }

    override suspend fun clearLastSuccessfulSyncAt() {
        state.value = null
    }
}
