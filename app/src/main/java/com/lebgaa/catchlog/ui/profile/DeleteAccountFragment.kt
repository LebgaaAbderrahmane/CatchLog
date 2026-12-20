package com.lebgaa.catchlog.ui.profile

import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentDeleteAccountBinding
import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.launch

class DeleteAccountFragment : Fragment() {

    private var _binding: FragmentDeleteAccountBinding? = null
    private val binding get() = requireNotNull(_binding)
    private var lastEmailErrorRes: Int? = null

    private val viewModel: DeleteAccountViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        DeleteAccountViewModel.factory(
            authRepository = container.authRepository,
            businessRepository = container.businessRepository,
            pendingChangesRepository = container.pendingChangesRepository,
            connectivityMonitor = container.connectivityMonitor,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDeleteAccountBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.confirmationEmailEdit.doAfterTextChanged {
            viewModel.onConfirmationEmailChanged(it?.toString().orEmpty())
        }
        binding.deleteAccountConfirmButton.setOnClickListener { viewModel.deleteAccount() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: DeleteAccountUiState) {
        binding.deleteWarning.text = when (state.role) {
            UserRole.OWNER -> if (state.businessName.isNotBlank()) {
                getString(
                    R.string.delete_account_owner_warning,
                    state.businessName,
                    state.currencyCode,
                )
            } else {
                getString(R.string.delete_account_owner_warning)
            }

            UserRole.CAPTAIN -> getString(R.string.delete_account_captain_warning)
            null -> getString(R.string.delete_account_unassigned_warning)
        }
        binding.deleteAccountEmail.text = getString(
            R.string.delete_account_signed_in_as,
            state.email,
        )
        binding.deletePendingWarning.isVisible = state.pendingCount > 0
        if (state.pendingCount > 0) {
            binding.deletePendingWarning.text = getString(
                R.string.delete_account_pending_warning,
                state.pendingCount,
            )
        }
        binding.deleteOfflineNotice.isVisible = !state.isOnline
        binding.confirmationEmailLayout.isErrorEnabled = state.emailErrorRes != null
        binding.confirmationEmailLayout.error = state.emailErrorRes?.let { getString(it) }
        if (state.emailErrorRes != null && lastEmailErrorRes == null) {
            val target = binding.confirmationEmailEdit
            target.post {
                if (target.isAttachedToWindow) {
                    target.requestFocus()
                    target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height), true)
                }
            }
        }
        lastEmailErrorRes = state.emailErrorRes
        binding.confirmationEmailEdit.isEnabled = !state.isDeleting
        binding.deleteAccountConfirmButton.isEnabled = !state.isDeleting && state.isOnline
        binding.deleteAccountConfirmButton.setText(
            if (state.isDeleting) {
                R.string.delete_account_deleting
            } else {
                R.string.delete_account_button
            },
        )
        binding.deleteProgress.isVisible = state.isDeleting
        binding.deleteError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.deleteError.setText(it) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
