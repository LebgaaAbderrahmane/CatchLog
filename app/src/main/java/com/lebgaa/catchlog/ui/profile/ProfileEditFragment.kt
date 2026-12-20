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
import com.lebgaa.catchlog.databinding.FragmentProfileEditBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.onImeDone
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import kotlinx.coroutines.launch

class ProfileEditFragment : Fragment() {

    private var _binding: FragmentProfileEditBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val errorFocus = FormErrorFocus()

    private val viewModel: ProfileEditViewModel by viewModels {
        ProfileEditViewModel.factory(
            (requireContext().applicationContext as CatchLogApplication)
                .container.authRepository,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentProfileEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        val initialState = viewModel.state.value
        binding.fullNameEdit.setText(initialState.fullName)
        binding.phoneEdit.setText(initialState.phone)
        binding.fullNameEdit.doAfterTextChanged { viewModel.onFullNameChanged(it?.toString().orEmpty()) }
        binding.phoneEdit.doAfterTextChanged { viewModel.onPhoneChanged(it?.toString().orEmpty()) }
        binding.fullNameEdit.onImeNext()
        binding.phoneEdit.onImeDone { viewModel.save() }
        binding.saveButton.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: ProfileEditUiState) {
        if (binding.fullNameEdit.text?.toString() != state.fullName) {
            binding.fullNameEdit.setText(state.fullName)
        }
        if (binding.phoneEdit.text?.toString() != state.phone) {
            binding.phoneEdit.setText(state.phone)
        }
        binding.fullNameLayout.showFieldError(state.errors["fullName"])
        binding.phoneLayout.showFieldError(state.errors["phone"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf("fullName" to binding.fullNameLayout, "phone" to binding.phoneLayout),
        )

        val messageRes = state.errorRes ?: state.messageRes
        binding.profileMessage.isVisible = messageRes != null
        binding.profileMessage.setTextColor(
            requireContext().getColor(
                if (state.errorRes != null) R.color.catchlog_error else R.color.catchlog_primary,
            ),
        )
        messageRes?.let { binding.profileMessage.setText(it) }

        binding.fullNameLayout.isEnabled = !state.isSaving
        binding.phoneLayout.isEnabled = !state.isSaving
        binding.saveButton.isEnabled = !state.isSaving
        binding.saveProgress.isVisible = state.isSaving
        binding.saveButton.setText(
            if (state.isSaving) R.string.profile_saving else R.string.profile_save,
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
