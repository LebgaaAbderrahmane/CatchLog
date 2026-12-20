package com.lebgaa.catchlog.ui.profile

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
import com.lebgaa.catchlog.databinding.FragmentChangePasswordBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.onImeDone
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import kotlinx.coroutines.launch

class ChangePasswordFragment : Fragment() {

    private var _binding: FragmentChangePasswordBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val errorFocus = FormErrorFocus()

    private val viewModel: ChangePasswordViewModel by viewModels {
        ChangePasswordViewModel.factory(
            (requireContext().applicationContext as CatchLogApplication)
                .container.authRepository,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentChangePasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        val initial = viewModel.state.value
        binding.currentPasswordEdit.setText(initial.currentPassword)
        binding.newPasswordEdit.setText(initial.newPassword)
        binding.confirmPasswordEdit.setText(initial.confirmPassword)
        binding.currentPasswordEdit.doAfterTextChanged {
            viewModel.onCurrentPasswordChanged(it?.toString().orEmpty())
        }
        binding.newPasswordEdit.doAfterTextChanged {
            viewModel.onNewPasswordChanged(it?.toString().orEmpty())
        }
        binding.confirmPasswordEdit.doAfterTextChanged {
            viewModel.onConfirmPasswordChanged(it?.toString().orEmpty())
        }
        binding.currentPasswordEdit.onImeNext()
        binding.newPasswordEdit.onImeNext()
        binding.confirmPasswordEdit.onImeDone { viewModel.submit() }
        binding.changePasswordButton.setOnClickListener { viewModel.submit() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: ChangePasswordUiState) {
        if (binding.currentPasswordEdit.text?.toString() != state.currentPassword) {
            binding.currentPasswordEdit.setText(state.currentPassword)
        }
        if (binding.newPasswordEdit.text?.toString() != state.newPassword) {
            binding.newPasswordEdit.setText(state.newPassword)
        }
        if (binding.confirmPasswordEdit.text?.toString() != state.confirmPassword) {
            binding.confirmPasswordEdit.setText(state.confirmPassword)
        }
        binding.currentPasswordLayout.showFieldError(state.errors["currentPassword"])
        binding.newPasswordLayout.showFieldError(state.errors["newPassword"])
        binding.confirmPasswordLayout.showFieldError(state.errors["confirmPassword"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf(
                "currentPassword" to binding.currentPasswordLayout,
                "newPassword" to binding.newPasswordLayout,
                "confirmPassword" to binding.confirmPasswordLayout,
            ),
        )

        val messageRes = state.errorRes ?: state.messageRes
        binding.passwordMessage.isVisible = messageRes != null
        binding.passwordMessage.setTextColor(
            requireContext().getColor(
                if (state.errorRes != null) R.color.catchlog_error else R.color.catchlog_primary,
            ),
        )
        messageRes?.let { binding.passwordMessage.setText(it) }

        binding.currentPasswordLayout.isEnabled = !state.isUpdating
        binding.newPasswordLayout.isEnabled = !state.isUpdating
        binding.confirmPasswordLayout.isEnabled = !state.isUpdating
        binding.changePasswordButton.isEnabled = !state.isUpdating
        binding.passwordProgress.isVisible = state.isUpdating
        binding.changePasswordButton.setText(
            if (state.isUpdating) R.string.profile_changing_password else R.string.profile_change_password_button,
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
