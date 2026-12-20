package com.lebgaa.catchlog.ui.profile

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileEditAndPasswordViewModelTest {

    private fun store(online: Boolean = true): FakeCatchLogStore = FakeCatchLogStore(
        isOnline = online,
        initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
        initialProfile = UserProfile(
            id = "owner-1",
            fullName = "Owner One",
            phone = "+213555000111",
            businessId = "biz-1",
            role = UserRole.OWNER,
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        ),
        initialBusiness = Business(
            id = "biz-1",
            ownerId = "owner-1",
            name = "Atlantic Fleet",
            currencyCode = "DZD",
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        ),
    )

    @Test
    fun profileEditValidationAndSuccessUpdateCache() = runBlocking {
        val store = store()
        val auth = FakeAuthRepository(store)
        val vm = ProfileEditViewModel(auth, CoroutineScope(Dispatchers.Unconfined))
        assertEquals("Owner One", vm.state.value.fullName)
        assertEquals("+213555000111", vm.state.value.phone)

        vm.onFullNameChanged("   ")
        vm.save()
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["fullName"]?.code)

        vm.onFullNameChanged("New Owner Name")
        vm.onPhoneChanged("+213555000222")
        vm.save()
        assertEquals(R.string.profile_saved, vm.state.value.messageRes)
        assertEquals("New Owner Name", store.profile.value?.fullName)
        assertEquals("+213555000222", store.profile.value?.phone)
    }

    @Test
    fun profileEditFailureKeepsInputAndShowsScreenError() {
        val store = store(online = false)
        val vm = ProfileEditViewModel(FakeAuthRepository(store), CoroutineScope(Dispatchers.Unconfined))
        vm.onFullNameChanged("Offline Name")
        vm.save()

        assertEquals("Offline Name", vm.state.value.fullName)
        assertEquals(R.string.auth_error_network_required, vm.state.value.errorRes)
        assertEquals("Owner One", store.profile.value?.fullName)
    }

    @Test
    fun passwordMismatchValidationAndSuccessClearsPasswords() {
        val store = store()
        val vm = ChangePasswordViewModel(FakeAuthRepository(store), CoroutineScope(Dispatchers.Unconfined))
        vm.onCurrentPasswordChanged("password1")
        vm.onNewPasswordChanged("newpassword1")
        vm.onConfirmPasswordChanged("different1")
        vm.submit()
        assertEquals(ValidationCode.INVALID_FORMAT, vm.state.value.errors["confirmPassword"]?.code)
        assertEquals("newpassword1", vm.state.value.newPassword)

        vm.onConfirmPasswordChanged("newpassword1")
        vm.submit()
        assertEquals(R.string.profile_password_changed, vm.state.value.messageRes)
        assertEquals("", vm.state.value.newPassword)
        assertEquals("", vm.state.value.currentPassword)
        assertEquals("", vm.state.value.confirmPassword)
    }

    @Test
    fun passwordOfflineFailurePreservesInput() {
        val store = store(online = false)
        val vm = ChangePasswordViewModel(FakeAuthRepository(store), CoroutineScope(Dispatchers.Unconfined))
        vm.onCurrentPasswordChanged("password1")
        vm.onNewPasswordChanged("newpassword1")
        vm.onConfirmPasswordChanged("newpassword1")
        vm.submit()

        assertEquals(R.string.auth_error_network_required, vm.state.value.errorRes)
        assertEquals("newpassword1", vm.state.value.newPassword)
        assertNull(vm.state.value.messageRes)
        assertTrue(vm.state.value.errors.isEmpty())
    }
}
