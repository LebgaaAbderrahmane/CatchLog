package com.lebgaa.catchlog.ui.entries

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
import com.lebgaa.catchlog.databinding.FragmentEntryEditorBinding
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.common.showFieldError
import kotlinx.coroutines.launch

class EntryEditorFragment : Fragment() {

    private var _binding: FragmentEntryEditorBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val tripId: String get() = requireArguments().getString(ARG_TRIP_ID).orEmpty()
    private val type: EntryType get() = parseEntryType(requireArguments().getString(ARG_ENTRY_TYPE))
    private val entryId: String? get() = requireArguments().getString(ARG_ENTRY_ID)?.takeIf { it.isNotBlank() }

    private val viewModel: EntryEditorViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        EntryEditorViewModel.factory(
            container.tripEntryRepository,
            container.tripRepository,
            container.membershipProvider,
            tripId,
            type,
            entryId,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentEntryEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val editing = entryId != null
        binding.toolbar.title = getString(if (editing) editTitleRes(type) else newTitleRes(type))
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.catchFields.isVisible = type == EntryType.CATCH

        val initial = viewModel.state.value
        binding.speciesEdit.setText(initial.species)
        binding.weightEdit.setText(initial.weightText)
        binding.qualityEdit.setText(initial.qualityGrade)
        binding.notesEdit.setText(initial.notes)
        binding.speciesEdit.doAfterTextChanged { viewModel.onSpeciesChanged(it?.toString().orEmpty()) }
        binding.weightEdit.doAfterTextChanged { viewModel.onWeightChanged(it?.toString().orEmpty()) }
        binding.qualityEdit.doAfterTextChanged { viewModel.onQualityChanged(it?.toString().orEmpty()) }
        binding.notesEdit.doAfterTextChanged { viewModel.onNotesChanged(it?.toString().orEmpty()) }
        binding.saveButton.setOnClickListener { viewModel.save() }
        binding.deleteButton.setOnClickListener { confirmDelete() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        if (event == EntryEditorEvent.Saved || event == EntryEditorEvent.Deleted) {
                            findNavController().navigateUp()
                        }
                    }
                }
            }
        }
    }

    private fun render(state: EntryEditorUiState) {
        if (binding.speciesEdit.text?.toString() != state.species) binding.speciesEdit.setText(state.species)
        if (binding.weightEdit.text?.toString() != state.weightText) binding.weightEdit.setText(state.weightText)
        if (binding.qualityEdit.text?.toString() != state.qualityGrade) binding.qualityEdit.setText(state.qualityGrade)
        if (binding.notesEdit.text?.toString() != state.notes) binding.notesEdit.setText(state.notes)
        binding.speciesLayout.showFieldError(state.errors["species"])
        binding.weightLayout.showFieldError(state.errors["weightGrams"])
        binding.qualityLayout.showFieldError(state.errors["qualityGrade"])
        binding.notesLayout.showFieldError(state.errors["notes"])

        val editable = !state.isReadOnly && !state.isLoading
        val enabled = editable && !state.isSaving && !state.isDeleting
        binding.speciesLayout.isEnabled = enabled
        binding.weightLayout.isEnabled = enabled
        binding.qualityLayout.isEnabled = enabled
        binding.notesLayout.isEnabled = enabled
        binding.loadingProgress.isVisible = state.isLoading
        binding.readOnlyNotice.isVisible = state.isReadOnly && !state.isLoading
        binding.editorError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.editorError.setText(it) }
        binding.saveButton.isVisible = editable
        binding.saveButton.isEnabled = enabled
        binding.saveButton.setText(if (state.isSaving) R.string.entry_saving else R.string.entry_save)
        binding.saveProgress.isVisible = state.isSaving
        binding.deleteButton.isVisible = editable && state.isEditing
        binding.deleteButton.isEnabled = enabled
        binding.deleteButton.setText(if (state.isDeleting) R.string.entry_deleting else R.string.entry_delete)
        binding.deleteProgress.isVisible = state.isDeleting
    }

    private fun confirmDelete() {
        ConfirmationDialog.show(
            context = requireContext(),
            titleRes = R.string.entry_delete_title,
            messageRes = R.string.entry_delete_message,
            confirmRes = R.string.entry_delete_confirm,
            onConfirm = { viewModel.deleteEntry() },
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
        const val ARG_ENTRY_TYPE = "entryType"
        const val ARG_ENTRY_ID = "entryId"
    }
}
