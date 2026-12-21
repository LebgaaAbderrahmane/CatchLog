package com.lebgaa.catchlog.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentProfileBinding
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val viewModel: ProfileViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        ProfileViewModel.factory(
            authRepository = container.authRepository,
            businessRepository = container.businessRepository,
            pendingChangesRepository = container.pendingChangesRepository,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.editProfileButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.profileEditFragment)
        }
        binding.changePasswordButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.changePasswordFragment)
        }
        binding.syncButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.syncPlaceholderFragment)
        }
        binding.logoutButton.setOnClickListener { viewModel.onLogoutRequested() }
        binding.deleteAccountButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.deleteAccountFragment)
        }
        binding.inviteCaptainButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.ownerInviteFragment)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is ProfileEvent.ShowLogoutWarning -> showLogoutWarning(event.pendingCount)
                        }
                    }
                }
            }
        }
    }

    private fun render(state: ProfileUiState) {
        binding.profileName.text = state.fullName
        binding.profileEmail.text = state.email
        binding.profileAvatar.text = initials(state.fullName)
        binding.profileRole.text = getString(
            R.string.profile_role_label,
            getString(
                when (state.role) {
                    UserRole.OWNER -> R.string.nav_role_label_owner
                    UserRole.CAPTAIN -> R.string.nav_role_label_captain
                    null -> R.string.profile_role_unassigned
                },
            ),
        )
        binding.profileBusiness.isVisible = state.businessName.isNotBlank()
        if (state.businessName.isNotBlank()) {
            binding.profileBusiness.text = getString(
                R.string.profile_business_label,
                state.businessName,
                state.currencyCode,
            )
        }
        binding.unassignedNotice.isVisible = state.role == null && state.businessId == null
        binding.inviteCaptainButton.isVisible = state.role == UserRole.OWNER

        binding.profileError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.profileError.setText(it) }

        binding.editProfileButton.isEnabled = !state.isLoggingOut
        binding.changePasswordButton.isEnabled = !state.isLoggingOut
        binding.logoutButton.isEnabled = !state.isLoggingOut
        binding.deleteAccountButton.isEnabled = !state.isLoggingOut
        binding.logoutProgress.isVisible = state.isLoggingOut
        binding.logoutButton.setText(
            if (state.isLoggingOut) R.string.profile_logging_out else R.string.profile_logout,
        )
    }

    private fun initials(fullName: String): String = fullName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "?" }

    private fun showLogoutWarning(pendingCount: Int) {
        ConfirmationDialog.show(
            context = requireContext(),
            titleRes = R.string.profile_logout_pending_title,
            messageRes = R.string.profile_logout_pending_message,
            confirmRes = R.string.profile_logout_confirm,
            onConfirm = { viewModel.onLogoutConfirmed() },
            messageArgs = arrayOf(pendingCount),
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
