package com.lebgaa.catchlog.ui.business

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerInviteViewModelTest {

    private fun ownerStore(): FakeCatchLogStore = FakeCatchLogStore(
        initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
        initialProfile = UserProfile(
            id = "owner-1",
            fullName = "Owner One",
            phone = null,
            businessId = "business-1",
            role = UserRole.OWNER,
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        ),
        initialBusiness = Business(
            id = "business-1",
            ownerId = "owner-1",
            name = "Business One",
            currencyCode = "DZD",
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        ),
    )

    @Test
    fun generatesInviteAndShowsBusinessSummary() = runBlocking {
        val store = ownerStore()
        val viewModel = OwnerInviteViewModel(
            businessRepository = FakeBusinessRepository(store),
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        assertEquals("Business One", viewModel.state.value.businessName)
        assertEquals("DZD", viewModel.state.value.currencyCode)

        viewModel.generateInvite()

        val invite = viewModel.state.value.invite
        assertNotNull(invite)
        assertTrue(invite!!.code.startsWith("INV-"))
        assertEquals("business-1", invite.businessId)
        assertNull(viewModel.state.value.errorRes)
        assertTrue(!viewModel.state.value.isGenerating)
    }

    @Test
    fun offlineGenerationShowsErrorAndKeepsPreviousInvite() = runBlocking {
        val store = ownerStore()
        val viewModel = OwnerInviteViewModel(
            businessRepository = FakeBusinessRepository(store),
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        viewModel.generateInvite()
        val firstInvite = viewModel.state.value.invite
        assertNotNull(firstInvite)

        store.isOnline = false
        viewModel.generateInvite()

        assertEquals(R.string.invite_error_offline, viewModel.state.value.errorRes)
        assertEquals(firstInvite, viewModel.state.value.invite)
    }
}
