package com.lebgaa.catchlog.ui.entries

import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.textfield.TextInputLayout
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentEntryEditorBinding
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.FishSpecies
import com.lebgaa.catchlog.domain.model.FishSpeciesCatalog
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.common.FormErrorFocus
import com.lebgaa.catchlog.ui.common.onImeDone
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.showFieldError
import com.lebgaa.catchlog.ui.common.showUtcDateTimePicker
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class EntryEditorFragment : Fragment() {

    private var _binding: FragmentEntryEditorBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val tripId: String get() = requireArguments().getString(ARG_TRIP_ID).orEmpty()
    private val type: EntryType get() = parseEntryType(requireArguments().getString(ARG_ENTRY_TYPE))
    private val entryId: String? get() = requireArguments().getString(ARG_ENTRY_ID)?.takeIf { it.isNotBlank() }
    private val errorFocus = FormErrorFocus()

    private var renderedSaleSpecies: List<FishSpecies>? = null
    private var renderedCatchSpeciesName: String? = null
    private var renderedSaleSpeciesName: String? = null
    private val speciesIconCache = mutableMapOf<Int, Drawable>()

    private val viewModel: EntryEditorViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        EntryEditorViewModel.factory(
            container.tripEntryRepository,
            container.tripRepository,
            container.businessRepository,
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
        renderedSaleSpecies = null
        renderedCatchSpeciesName = null
        renderedSaleSpeciesName = null
        speciesIconCache.clear()

        val editing = entryId != null
        binding.toolbar.title = getString(if (editing) editTitleRes(type) else newTitleRes(type))
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.catchFields.isVisible = type == EntryType.CATCH
        binding.expenseFields.isVisible = type == EntryType.EXPENSE
        binding.saleFields.isVisible = type == EntryType.SALE
        binding.speciesLayout.setStartIconScaleType(ImageView.ScaleType.CENTER)
        binding.saleSpeciesLayout.setStartIconScaleType(ImageView.ScaleType.CENTER)

        val initial = viewModel.state.value
        binding.weightEdit.setText(initial.weightText)
        binding.qualityEdit.setText(initial.qualityGrade)
        binding.notesEdit.setText(initial.notes)
        binding.amountEdit.setText(initial.amountText)
        binding.expenseDateEdit.setText(initial.dateTimeText)
        binding.expenseNoteEdit.setText(initial.notes)
        binding.saleWeightEdit.setText(initial.weightText)
        binding.saleAmountEdit.setText(initial.amountText)
        binding.saleDateEdit.setText(initial.dateTimeText)
        binding.saleBuyerEdit.setText(initial.buyerName)

        binding.weightEdit.doAfterTextChanged { viewModel.onWeightChanged(it?.toString().orEmpty()) }
        binding.qualityEdit.doAfterTextChanged { viewModel.onQualityChanged(it?.toString().orEmpty()) }
        binding.notesEdit.doAfterTextChanged { viewModel.onNotesChanged(it?.toString().orEmpty()) }
        binding.amountEdit.doAfterTextChanged { viewModel.onAmountChanged(it?.toString().orEmpty()) }
        binding.expenseDateEdit.doAfterTextChanged { viewModel.onDateTimeChanged(it?.toString().orEmpty()) }
        binding.expenseNoteEdit.doAfterTextChanged { viewModel.onNotesChanged(it?.toString().orEmpty()) }
        binding.saleWeightEdit.doAfterTextChanged { viewModel.onWeightChanged(it?.toString().orEmpty()) }
        binding.saleAmountEdit.doAfterTextChanged { viewModel.onAmountChanged(it?.toString().orEmpty()) }
        binding.saleDateEdit.doAfterTextChanged { viewModel.onDateTimeChanged(it?.toString().orEmpty()) }
        binding.saleBuyerEdit.doAfterTextChanged { viewModel.onBuyerChanged(it?.toString().orEmpty()) }
        val pickExpenseDate = {
            binding.expenseDateEdit.showUtcDateTimePicker { viewModel.onDateTimeChanged(it) }
        }
        val pickSaleDate = {
            binding.saleDateEdit.showUtcDateTimePicker { viewModel.onDateTimeChanged(it) }
        }
        binding.expenseDateEdit.setOnClickListener { pickExpenseDate() }
        binding.saleDateEdit.setOnClickListener { pickSaleDate() }
        binding.expenseDateLayout.setEndIconOnClickListener { pickExpenseDate() }
        binding.saleDateLayout.setEndIconOnClickListener { pickSaleDate() }
        binding.weightEdit.onImeNext()
        binding.qualityEdit.onImeNext()
        binding.amountEdit.onImeNext()
        binding.expenseDateEdit.onImeNext()
        binding.saleWeightEdit.onImeNext()
        binding.saleAmountEdit.onImeNext()
        binding.saleDateEdit.onImeNext()
        binding.saleBuyerEdit.onImeDone { viewModel.save() }
        binding.categoryDropdown.setOnItemClickListener { _, _, position, _ ->
            ExpenseCategory.entries.getOrNull(position)?.let { viewModel.onCategorySelected(it) }
        }
        binding.saveButton.setOnClickListener { viewModel.save() }
        binding.deleteButton.setOnClickListener { confirmDelete() }

        when (type) {
            EntryType.CATCH -> {
                binding.speciesDropdown.setAdapter(
                    FishSpeciesDropdownAdapter(requireContext(), FishSpeciesCatalog.all),
                )
                binding.speciesDropdown.setOnItemClickListener { _, _, position, _ ->
                    FishSpeciesCatalog.all.getOrNull(position)?.let { viewModel.onSpeciesChanged(it.name) }
                }
            }

            EntryType.EXPENSE -> {
                val categoryLabels = ExpenseCategory.entries.map { getString(expenseCategoryLabelRes(it)) }
                binding.categoryDropdown.setAdapter(
                    ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, categoryLabels),
                )
            }

            EntryType.SALE -> {
                binding.saleSpeciesDropdown.setOnItemClickListener { _, _, position, _ ->
                    viewModel.state.value.availableSaleSpecies.getOrNull(position)?.let {
                        viewModel.onSpeciesChanged(it.name)
                    }
                }
            }
        }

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
        when (type) {
            EntryType.CATCH -> renderCatchSpecies(state.species)
            EntryType.SALE -> renderSaleSpecies(state.species, state.availableSaleSpecies)
            EntryType.EXPENSE -> Unit
        }

        if (binding.weightEdit.text?.toString() != state.weightText) binding.weightEdit.setText(state.weightText)
        if (binding.qualityEdit.text?.toString() != state.qualityGrade) binding.qualityEdit.setText(state.qualityGrade)
        if (binding.notesEdit.text?.toString() != state.notes) binding.notesEdit.setText(state.notes)
        if (binding.amountEdit.text?.toString() != state.amountText) binding.amountEdit.setText(state.amountText)
        if (binding.expenseDateEdit.text?.toString() != state.dateTimeText) {
            binding.expenseDateEdit.setText(state.dateTimeText)
        }
        if (binding.expenseNoteEdit.text?.toString() != state.notes) {
            binding.expenseNoteEdit.setText(state.notes)
        }
        if (binding.saleWeightEdit.text?.toString() != state.weightText) {
            binding.saleWeightEdit.setText(state.weightText)
        }
        if (binding.saleAmountEdit.text?.toString() != state.amountText) {
            binding.saleAmountEdit.setText(state.amountText)
        }
        if (binding.saleDateEdit.text?.toString() != state.dateTimeText) {
            binding.saleDateEdit.setText(state.dateTimeText)
        }
        if (binding.saleBuyerEdit.text?.toString() != state.buyerName) {
            binding.saleBuyerEdit.setText(state.buyerName)
        }

        binding.speciesLayout.showFieldError(state.errors["species"])
        binding.weightLayout.showFieldError(state.errors["weightGrams"])
        binding.qualityLayout.showFieldError(state.errors["qualityGrade"])
        binding.notesLayout.showFieldError(state.errors["notes"])
        binding.amountLayout.showFieldError(state.errors["amountMinor"])
        binding.expenseDateLayout.showFieldError(state.errors["incurredAt"])
        binding.expenseNoteLayout.showFieldError(state.errors["note"])
        binding.saleSpeciesLayout.showFieldError(state.errors["species"])
        binding.saleWeightLayout.showFieldError(state.errors["weightGrams"])
        binding.saleAmountLayout.showFieldError(state.errors["totalAmountMinor"])
        binding.saleDateLayout.showFieldError(state.errors["soldAt"])
        binding.saleBuyerLayout.showFieldError(state.errors["buyerName"])
        val orderedErrorFields = when (type) {
            EntryType.CATCH -> listOf(
                "species" to binding.speciesLayout,
                "weightGrams" to binding.weightLayout,
                "qualityGrade" to binding.qualityLayout,
                "notes" to binding.notesLayout,
            )

            EntryType.EXPENSE -> listOf(
                "amountMinor" to binding.amountLayout,
                "incurredAt" to binding.expenseDateLayout,
                "note" to binding.expenseNoteLayout,
            )

            EntryType.SALE -> listOf(
                "species" to binding.saleSpeciesLayout,
                "weightGrams" to binding.saleWeightLayout,
                "totalAmountMinor" to binding.saleAmountLayout,
                "soldAt" to binding.saleDateLayout,
                "buyerName" to binding.saleBuyerLayout,
            )
        }
        errorFocus.focusFirstNewError(state.errors, orderedErrorFields)

        if (type == EntryType.EXPENSE) {
            val selectedCategory = getString(expenseCategoryLabelRes(state.category))
            if (binding.categoryDropdown.text?.toString() != selectedCategory) {
                binding.categoryDropdown.setText(selectedCategory, false)
            }
        }
        val amountHint = if (state.currencyCode.isNotBlank()) {
            getString(R.string.entry_amount_label, state.currencyCode)
        } else {
            getString(R.string.entry_amount_label_generic)
        }
        binding.amountLayout.hint = amountHint
        binding.saleAmountLayout.hint = amountHint

        val editable = !state.isReadOnly && !state.isLoading
        val enabled = editable && !state.isSaving && !state.isDeleting
        binding.speciesLayout.isEnabled = enabled
        binding.weightLayout.isEnabled = enabled
        binding.qualityLayout.isEnabled = enabled
        binding.notesLayout.isEnabled = enabled
        binding.categoryLayout.isEnabled = enabled
        binding.amountLayout.isEnabled = enabled
        binding.expenseDateLayout.isEnabled = enabled
        binding.expenseNoteLayout.isEnabled = enabled
        val hasSaleSpecies = state.availableSaleSpecies.isNotEmpty()
        binding.saleSpeciesLayout.isEnabled = enabled && hasSaleSpecies
        val saleSpeciesHelper = when {
            type != EntryType.SALE || state.isLoading || hasSaleSpecies -> null
            !state.tripHasCatches -> getString(R.string.entry_sale_species_requires_catch)
            else -> getString(R.string.entry_sale_species_no_matching_catch)
        }
        if (binding.saleSpeciesLayout.helperText?.toString() != saleSpeciesHelper) {
            binding.saleSpeciesLayout.helperText = saleSpeciesHelper
        }
        binding.saleWeightLayout.isEnabled = enabled
        binding.saleAmountLayout.isEnabled = enabled
        binding.saleDateLayout.isEnabled = enabled
        binding.saleBuyerLayout.isEnabled = enabled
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

    private fun renderCatchSpecies(species: String) {
        if (binding.speciesDropdown.text?.toString() != species) {
            binding.speciesDropdown.setText(species, false)
        }
        if (renderedCatchSpeciesName != species) {
            renderedCatchSpeciesName = species
            binding.speciesLayout.startIconDrawable = speciesIconFor(species)
        }
    }

    private fun renderSaleSpecies(species: String, availableSpecies: List<FishSpecies>) {
        if (renderedSaleSpecies != availableSpecies) {
            renderedSaleSpecies = availableSpecies
            binding.saleSpeciesDropdown.setAdapter(
                FishSpeciesDropdownAdapter(requireContext(), availableSpecies),
            )
        }
        if (binding.saleSpeciesDropdown.text?.toString() != species) {
            binding.saleSpeciesDropdown.setText(species, false)
        }
        if (renderedSaleSpeciesName != species) {
            renderedSaleSpeciesName = species
            binding.saleSpeciesLayout.startIconDrawable = speciesIconFor(species)
        }
    }

    private fun speciesIconFor(speciesName: String): Drawable? {
        val species = FishSpeciesCatalog.findByName(speciesName) ?: return null
        val iconRes = FishSpeciesIcons.drawableRes(species) ?: return null
        return speciesIconCache.getOrPut(iconRes) {
            val raw = requireNotNull(ContextCompat.getDrawable(requireContext(), iconRes))
            val maxPx = (21 * resources.displayMetrics.density).roundToInt()
            val width = raw.intrinsicWidth.takeIf { it > 0 } ?: maxPx
            val height = raw.intrinsicHeight.takeIf { it > 0 } ?: maxPx
            val scale = minOf(maxPx.toFloat() / width, maxPx.toFloat() / height)
            val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
            val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)
            raw.toBitmap(targetWidth, targetHeight).toDrawable(resources)
        }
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
        renderedSaleSpecies = null
        renderedCatchSpeciesName = null
        renderedSaleSpeciesName = null
        speciesIconCache.clear()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
        const val ARG_ENTRY_TYPE = "entryType"
        const val ARG_ENTRY_ID = "entryId"
    }
}
