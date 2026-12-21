package com.lebgaa.catchlog.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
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
import com.lebgaa.catchlog.databinding.FragmentSignupBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.onImeDone
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import kotlinx.coroutines.launch

class SignupFragment : Fragment() {

    private var _binding: FragmentSignupBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val errorFocus = FormErrorFocus()

    private val mode: SignupMode
        get() = when (arguments?.getString(ARG_MODE)) {
            SignupMode.CAPTAIN.name -> SignupMode.CAPTAIN
            else -> SignupMode.OWNER
        }

    private val viewModel: SignupViewModel by viewModels {
        SignupViewModel.factory(
            authRepository = (requireContext().applicationContext as CatchLogApplication)
                .container.authRepository,
            mode = mode,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSignupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isOwner = mode == SignupMode.OWNER
        binding.toolbar.title = getString(
            if (isOwner) R.string.auth_signup_owner_title else R.string.auth_signup_captain_title,
        )
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.businessNameLayout.isVisible = isOwner
        binding.currencyLayout.isVisible = isOwner
        binding.inviteCodeLayout.isVisible = !isOwner

        val initialState = viewModel.state.value
        binding.fullNameEdit.setText(initialState.fullName)
        binding.emailEdit.setText(initialState.email)
        binding.passwordEdit.setText(initialState.password)
        binding.businessNameEdit.setText(initialState.businessName)
        val currencies = resources.getStringArray(R.array.supported_currencies)
        binding.currencyEdit.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, currencies),
        )
        binding.currencyEdit.setText(initialState.currencyCode, false)
        binding.currencyEdit.setOnItemClickListener { _, _, position, _ ->
            viewModel.onCurrencyChanged(currencies[position])
        }
        binding.inviteCodeEdit.setText(initialState.inviteCode)

        binding.fullNameEdit.doAfterTextChanged { viewModel.onFullNameChanged(it?.toString().orEmpty()) }
        binding.emailEdit.doAfterTextChanged { viewModel.onEmailChanged(it?.toString().orEmpty()) }
        binding.passwordEdit.doAfterTextChanged { viewModel.onPasswordChanged(it?.toString().orEmpty()) }
        binding.businessNameEdit.doAfterTextChanged {
            viewModel.onBusinessNameChanged(it?.toString().orEmpty())
        }
        binding.currencyEdit.doAfterTextChanged { viewModel.onCurrencyChanged(it?.toString().orEmpty()) }
        binding.inviteCodeEdit.doAfterTextChanged { viewModel.onInviteCodeChanged(it?.toString().orEmpty()) }
        binding.fullNameEdit.onImeNext()
        binding.emailEdit.onImeNext()
        binding.passwordEdit.onImeNext()
        binding.businessNameEdit.onImeNext()
        binding.currencyEdit.onImeDone { viewModel.submit() }
        binding.inviteCodeEdit.onImeDone { viewModel.submit() }
        binding.submitButton.setOnClickListener { viewModel.submit() }
        binding.checkEmailBackButton.setOnClickListener {
            viewModel.clearConfirmation()
            findNavController().navigateUp()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: SignupUiState) {
        val isOwner = mode == SignupMode.OWNER
        if (binding.fullNameEdit.text?.toString() != state.fullName) {
            binding.fullNameEdit.setText(state.fullName)
        }
        if (binding.emailEdit.text?.toString() != state.email) {
            binding.emailEdit.setText(state.email)
        }
        if (binding.passwordEdit.text?.toString() != state.password) {
            binding.passwordEdit.setText(state.password)
        }
        if (binding.businessNameEdit.text?.toString() != state.businessName) {
            binding.businessNameEdit.setText(state.businessName)
        }
        if (binding.currencyEdit.text?.toString() != state.currencyCode) {
            binding.currencyEdit.setText(state.currencyCode, false)
        }
        if (binding.inviteCodeEdit.text?.toString() != state.inviteCode) {
            binding.inviteCodeEdit.setText(state.inviteCode)
        }

        binding.fullNameLayout.showFieldError(state.errors["fullName"])
        binding.emailLayout.showFieldError(state.errors["email"])
        binding.passwordLayout.showFieldError(state.errors["password"])
        binding.businessNameLayout.showFieldError(state.errors["businessName"])
        binding.currencyLayout.showFieldError(state.errors["currencyCode"])
        binding.inviteCodeLayout.showFieldError(state.errors["inviteCode"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf(
                "fullName" to binding.fullNameLayout,
                "email" to binding.emailLayout,
                "password" to binding.passwordLayout,
                "businessName" to binding.businessNameLayout,
                "currencyCode" to binding.currencyLayout,
                "inviteCode" to binding.inviteCodeLayout,
            ),
        )

        binding.screenError.isVisible = state.screenErrorRes != null
        state.screenErrorRes?.let { binding.screenError.setText(it) }

        val enabled = !state.isSubmitting && state.awaitingConfirmationForEmail == null
        binding.fullNameLayout.isEnabled = enabled
        binding.emailLayout.isEnabled = enabled
        binding.passwordLayout.isEnabled = enabled
        binding.businessNameLayout.isEnabled = enabled
        binding.currencyLayout.isEnabled = enabled
        binding.inviteCodeLayout.isEnabled = enabled
        binding.submitButton.isEnabled = enabled
        binding.submitProgress.isVisible = state.isSubmitting
        binding.submitButton.setText(
            when {
                state.isSubmitting -> R.string.auth_signup_submitting
                isOwner -> R.string.auth_signup_owner_submit
                else -> R.string.auth_signup_captain_submit
            },
        )

        val awaitingEmail = state.awaitingConfirmationForEmail
        binding.signupFormContainer.isVisible = awaitingEmail == null
        binding.checkEmailContainer.isVisible = awaitingEmail != null
        if (awaitingEmail != null) {
            binding.checkEmailMessage.text = getString(R.string.auth_check_email_message, awaitingEmail)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_MODE = "mode"
    }
}
