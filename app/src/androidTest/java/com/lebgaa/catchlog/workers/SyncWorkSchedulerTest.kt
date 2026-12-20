package com.lebgaa.catchlog.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SyncWorkSchedulerTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setExecutor(SynchronousExecutor())
                .build(),
        )
    }

    @Test
    fun uniqueNetworkConstrainedWorkIsReusedAndCancelled() = runBlocking {
        val workManager = WorkManager.getInstance(context)
        val accountKey = "account-${UUID.randomUUID()}"
        val workName = WorkManagerSyncScheduler.workName(accountKey)
        val scheduler = WorkManagerSyncScheduler(workManager)

        assertTrue(workName.startsWith("catchlog-sync-"))
        assertFalse(workName.contains(accountKey))
        assertEquals(workName, WorkManagerSyncScheduler.workName(accountKey))

        scheduler.schedule(accountKey)
        scheduler.schedule(accountKey)

        val enqueued = withContext(Dispatchers.IO) {
            workManager.getWorkInfosForUniqueWork(workName).get()
        }
        assertEquals(1, enqueued.size)
        val info = enqueued.single()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        assertTrue(info.tags.contains(WorkManagerSyncScheduler.TAG))

        scheduler.cancel(accountKey)
        val cancelled = withContext(Dispatchers.IO) {
            workManager.getWorkInfosForUniqueWork(workName).get()
        }.single()
        assertEquals(WorkInfo.State.CANCELLED, cancelled.state)
    }
}
