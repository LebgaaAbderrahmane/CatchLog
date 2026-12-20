package com.lebgaa.catchlog.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataStoreSyncStatusStoreTest {
    @Test
    fun persistsLastSuccessfulSyncTimeForUiStatus() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = DataStoreSyncStatusStore(context)
        store.setLastSuccessfulSyncAt(123_456L)
        assertEquals(123_456L, store.lastSuccessfulSyncAt.first())
    }
}
