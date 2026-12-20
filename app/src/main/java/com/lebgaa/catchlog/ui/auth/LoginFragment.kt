package com.lebgaa.catchlog.ui.auth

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
import com.lebgaa.catchlog.databinding.FragmentLoginBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.onImeDone
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val errorFocus = FormErrorFocus()

    private val viewModel: LoginViewModel by viewModels {
        LoginViewModel.factory(
            (requireContext().applicationContext as CatchLogApplication).container.authRepository,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val container = (requireContext().applicationContext as CatchLogApplication).container
        binding.backendNotice.isVisible = !container.backendConfigured

        val initialState = viewModel.state.value
        binding.emailEdit.setText(initialState.email)
        binding.passwordEdit.setText(initialState.password)

        binding.emailEdit.doAfterTextChanged { viewModel.onEmailChanged(it?.toString().orEmpty()) }
        binding.passwordEdit.doAfterTextChanged { viewModel.onPasswordChanged(it?.toString().orEmpty()) }
        binding.emailEdit.onImeNext()
        binding.passwordEdit.onImeDone { viewModel.submit() }
        binding.loginButton.setOnClickListener { viewModel.submit() }
        binding.createOwnerButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.signupOwnerFragment)
        }
        binding.joinCaptainButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.signupCaptainFragment)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: LoginUiState) {
        if (binding.emailEdit.text?.toString() != state.email) {
            binding.emailEdit.setText(state.email)
        }
        if (binding.passwordEdit.text?.toString() != state.password) {
            binding.passwordEdit.setText(state.password)
        }
        binding.emailLayout.showFieldError(state.errors["email"])
        binding.passwordLayout.showFieldError(state.errors["password"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf("email" to binding.emailLayout, "password" to binding.passwordLayout),
        )

        binding.screenError.isVisible = state.screenErrorRes != null
        state.screenErrorRes?.let { binding.screenError.setText(it) }

        val enabled = !state.isSubmitting
        binding.emailLayout.isEnabled = enabled
        binding.passwordLayout.isEnabled = enabled
        binding.loginButton.isEnabled = enabled
        binding.createOwnerButton.isEnabled = enabled
        binding.joinCaptainButton.isEnabled = enabled
        binding.loginProgress.isVisible = state.isSubmitting
        binding.loginButton.setText(
            if (state.isSubmitting) R.string.auth_login_submitting else R.string.auth_login_submit,
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
