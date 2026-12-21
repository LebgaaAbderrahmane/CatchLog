package com.lebgaa.catchlog.ui.patterns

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
import com.google.android.material.snackbar.Snackbar
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentSampleFormBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.clearFieldError
import com.lebgaa.catchlog.ui.common.onImeDone
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import com.lebgaa.catchlog.ui.common.showUtcDatePicker
import kotlinx.coroutines.launch

class SampleFormFragment : Fragment() {

    private var _binding: FragmentSampleFormBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val viewModel: SampleFormViewModel by viewModels()
    private val errorFocus = FormErrorFocus()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSampleFormBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }

        val initialState = viewModel.state.value
        binding.nameEdit.setText(initialState.name)
        binding.quantityEdit.setText(initialState.quantity)
        binding.dateEdit.setText(initialState.date)

        binding.nameEdit.doAfterTextChanged { viewModel.onNameChanged(it?.toString().orEmpty()) }
        binding.quantityEdit.doAfterTextChanged { viewModel.onQuantityChanged(it?.toString().orEmpty()) }
        binding.dateEdit.doAfterTextChanged { viewModel.onDateChanged(it?.toString().orEmpty()) }
        binding.nameEdit.onImeNext()
        binding.quantityEdit.onImeNext()
        binding.dateEdit.setOnClickListener {
            binding.dateEdit.showUtcDatePicker { viewModel.onDateChanged(it) }
        }
        binding.dateLayout.setEndIconOnClickListener {
            binding.dateEdit.showUtcDatePicker { viewModel.onDateChanged(it) }
        }
        binding.submitButton.setOnClickListener { viewModel.submit() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state.collect(::render)
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            SampleFormEvent.Submitted -> Snackbar.make(
                                binding.root,
                                R.string.sample_form_success,
                                Snackbar.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            }
        }
    }

    private fun render(state: SampleFormUiState) {
        if (binding.nameEdit.text?.toString() != state.name) {
            binding.nameEdit.setText(state.name)
        }
        if (binding.quantityEdit.text?.toString() != state.quantity) {
            binding.quantityEdit.setText(state.quantity)
        }
        if (binding.dateEdit.text?.toString() != state.date) {
            binding.dateEdit.setText(state.date)
        }

        binding.nameLayout.showFieldError(state.errors["name"])
        binding.quantityLayout.showFieldError(state.errors["quantity"])
        binding.dateLayout.showFieldError(state.errors["date"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf(
                "name" to binding.nameLayout,
                "quantity" to binding.quantityLayout,
                "date" to binding.dateLayout,
            ),
        )

        val enabled = !state.isSubmitting
        binding.nameLayout.isEnabled = enabled
        binding.quantityLayout.isEnabled = enabled
        binding.dateLayout.isEnabled = enabled
        binding.submitButton.isEnabled = enabled
        binding.submitButton.setText(
            if (state.isSubmitting) R.string.sample_form_submitting else R.string.sample_form_submit,
        )
        binding.submitProgress.isVisible = state.isSubmitting
        if (!state.isSubmitting && state.errors.isEmpty()) {
            binding.nameLayout.clearFieldError()
            binding.quantityLayout.clearFieldError()
            binding.dateLayout.clearFieldError()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
