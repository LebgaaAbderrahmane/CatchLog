package com.lebgaa.catchlog.ui.vessels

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
import com.lebgaa.catchlog.databinding.FragmentVesselEditorBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import kotlinx.coroutines.launch

class VesselEditorFragment : Fragment() {

    private var _binding: FragmentVesselEditorBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val errorFocus = FormErrorFocus()
    private val vesselId: String? get() = arguments?.getString(ARG_VESSEL_ID)?.takeIf { it.isNotBlank() }

    private val viewModel: VesselEditorViewModel by viewModels {
        VesselEditorViewModel.factory(
            (requireContext().applicationContext as CatchLogApplication).container.vesselRepository,
            vesselId,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentVesselEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isEditing = vesselId != null
        binding.toolbar.title = getString(
            if (isEditing) R.string.vessel_edit_title else R.string.vessel_new_title,
        )
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        val initial = viewModel.state.value
        binding.nameEdit.setText(initial.name)
        binding.registrationEdit.setText(initial.registrationNumber)
        binding.notesEdit.setText(initial.notes)
        binding.nameEdit.doAfterTextChanged { viewModel.onNameChanged(it?.toString().orEmpty()) }
        binding.registrationEdit.doAfterTextChanged { viewModel.onRegistrationChanged(it?.toString().orEmpty()) }
        binding.notesEdit.doAfterTextChanged { viewModel.onNotesChanged(it?.toString().orEmpty()) }
        binding.nameEdit.onImeNext()
        binding.registrationEdit.onImeNext()
        binding.saveButton.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        if (event == VesselEditorEvent.Saved) findNavController().navigateUp()
                    }
                }
            }
        }
    }

    private fun render(state: VesselEditorUiState) {
        if (binding.nameEdit.text?.toString() != state.name) binding.nameEdit.setText(state.name)
        if (binding.registrationEdit.text?.toString() != state.registrationNumber) {
            binding.registrationEdit.setText(state.registrationNumber)
        }
        if (binding.notesEdit.text?.toString() != state.notes) binding.notesEdit.setText(state.notes)

        binding.nameLayout.showFieldError(state.errors["name"])
        binding.registrationLayout.showFieldError(state.errors["registrationNumber"])
        binding.notesLayout.showFieldError(state.errors["notes"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf(
                "name" to binding.nameLayout,
                "registrationNumber" to binding.registrationLayout,
                "notes" to binding.notesLayout,
            ),
        )

        binding.editorError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.editorError.setText(it) }
        binding.loadingProgress.isVisible = state.isLoading
        val enabled = !state.isSaving && !state.isLoading
        binding.nameLayout.isEnabled = enabled
        binding.registrationLayout.isEnabled = enabled
        binding.notesLayout.isEnabled = enabled
        binding.saveButton.isEnabled = enabled
        binding.saveProgress.isVisible = state.isSaving
        binding.saveButton.setText(if (state.isSaving) R.string.vessel_saving else R.string.vessel_save)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_VESSEL_ID = "vesselId"
    }
}
