package com.lebgaa.catchlog.ui.trips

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
import com.lebgaa.catchlog.databinding.FragmentTripEditorBinding
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.showUtcDateTimePicker
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import kotlinx.coroutines.launch

class TripEditorFragment : Fragment() {

    private var _binding: FragmentTripEditorBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val tripId: String? get() = arguments?.getString(ARG_TRIP_ID)?.takeIf { it.isNotBlank() }
    private val errorFocus = FormErrorFocus()

    private val viewModel: TripEditorViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        TripEditorViewModel.factory(
            container.tripRepository,
            container.vesselRepository,
            tripId,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTripEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isEditing = tripId != null
        binding.toolbar.title = getString(
            if (isEditing) R.string.trip_editor_edit_title else R.string.trip_editor_new_title,
        )
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }

        val initial = viewModel.state.value
        binding.departureEdit.setText(initial.departureAtText)
        binding.returnEdit.setText(initial.returnAtText)
        binding.areaEdit.setText(initial.generalArea)
        binding.notesEdit.setText(initial.notes)

        binding.vesselDropdown.setOnItemClickListener { _, _, position, _ ->
            viewModel.state.value.vesselOptions.getOrNull(position)?.let {
                viewModel.onVesselSelected(it.id)
            }
        }
        binding.departureEdit.doAfterTextChanged { viewModel.onDepartureChanged(it?.toString().orEmpty()) }
        binding.returnEdit.doAfterTextChanged { viewModel.onReturnChanged(it?.toString().orEmpty()) }
        binding.areaEdit.doAfterTextChanged { viewModel.onGeneralAreaChanged(it?.toString().orEmpty()) }
        binding.notesEdit.doAfterTextChanged { viewModel.onNotesChanged(it?.toString().orEmpty()) }
        val pickDeparture = {
            binding.departureEdit.showUtcDateTimePicker { viewModel.onDepartureChanged(it) }
        }
        val pickReturn = {
            binding.returnEdit.showUtcDateTimePicker { viewModel.onReturnChanged(it) }
        }
        binding.departureEdit.setOnClickListener { pickDeparture() }
        binding.returnEdit.setOnClickListener { pickReturn() }
        binding.departureLayout.setEndIconOnClickListener { pickDeparture() }
        binding.returnLayout.setEndIconOnClickListener { pickReturn() }
        binding.areaEdit.onImeNext()
        binding.saveButton.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        if (event == TripEditorEvent.Saved) findNavController().navigateUp()
                    }
                }
            }
        }
    }

    private fun render(state: TripEditorUiState) {
        val names = state.vesselOptions.map { it.name }
        binding.vesselDropdown.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, names),
        )
        val selectedName = state.vesselOptions.firstOrNull { it.id == state.vesselId }?.name.orEmpty()
        if (binding.vesselDropdown.text?.toString() != selectedName) {
            binding.vesselDropdown.setText(selectedName, false)
        }
        binding.vesselEmptyNotice.isVisible = state.vesselOptions.isEmpty() && !state.isLoading
        binding.vesselLayout.showFieldError(state.errors["vesselId"])

        if (binding.departureEdit.text?.toString() != state.departureAtText) {
            binding.departureEdit.setText(state.departureAtText)
        }
        if (binding.returnEdit.text?.toString() != state.returnAtText) {
            binding.returnEdit.setText(state.returnAtText)
        }
        if (binding.areaEdit.text?.toString() != state.generalArea) {
            binding.areaEdit.setText(state.generalArea)
        }
        if (binding.notesEdit.text?.toString() != state.notes) {
            binding.notesEdit.setText(state.notes)
        }
        binding.departureLayout.showFieldError(state.errors["departureAt"])
        binding.returnLayout.showFieldError(state.errors["returnAt"])
        binding.areaLayout.showFieldError(state.errors["generalArea"])
        binding.notesLayout.showFieldError(state.errors["notes"])
        errorFocus.focusFirstNewError(
            state.errors,
            listOf(
                "vesselId" to binding.vesselLayout,
                "departureAt" to binding.departureLayout,
                "returnAt" to binding.returnLayout,
                "generalArea" to binding.areaLayout,
                "notes" to binding.notesLayout,
            ),
        )

        binding.editorMeta.isVisible = state.isEditing && state.reference.isNotBlank()
        if (state.isEditing && state.reference.isNotBlank()) {
            val statusLabel = state.status?.let { getString(tripStatusLabelRes(it)) }.orEmpty()
            binding.editorMeta.text = getString(
                R.string.trip_editor_meta,
                state.reference,
                statusLabel,
                getString(R.string.trip_editor_meta_captain, state.captainName),
            )
        }
        binding.editorError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.editorError.setText(it) }
        binding.loadingProgress.isVisible = state.isLoading

        val enabled = !state.isSaving && !state.isLoading
        binding.vesselLayout.isEnabled = enabled
        binding.departureLayout.isEnabled = enabled
        binding.returnLayout.isEnabled = enabled
        binding.areaLayout.isEnabled = enabled
        binding.notesLayout.isEnabled = enabled
        binding.saveButton.isEnabled = enabled
        binding.saveProgress.isVisible = state.isSaving
        binding.saveButton.setText(if (state.isSaving) R.string.trip_saving else R.string.trip_save)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}
