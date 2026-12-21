package com.lebgaa.catchlog.ui.trips

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.DialogTripFiltersBinding
import com.lebgaa.catchlog.databinding.FragmentTripListBinding
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.FormParsers
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.common.onImeSearch
import com.lebgaa.catchlog.ui.common.showFieldError
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

class TripListFragment : Fragment() {

    private var _binding: FragmentTripListBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val adapter = TripAdapter(::openDetail)
    private var syncingControls = false
    private var filterSheet: BottomSheetDialog? = null
    private var sheetBinding: DialogTripFiltersBinding? = null

    private val viewModel: TripListViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        TripListViewModel.factory(
            container.tripRepository,
            container.vesselRepository,
            container.membershipProvider,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTripListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.tripList.layoutManager = LinearLayoutManager(requireContext())
        binding.tripList.setHasFixedSize(true)
        binding.tripList.adapter = adapter
        binding.addTripButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.tripEditorFragment)
        }
        binding.searchEdit.doAfterTextChanged {
            if (!syncingControls) viewModel.onSearchChanged(it?.toString().orEmpty())
        }
        binding.searchEdit.onImeSearch()
        binding.filterButton.setOnClickListener { showFilterSheet() }
        binding.clearFiltersButton.setOnClickListener { viewModel.clearFilters() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: TripListUiState) {
        if (binding.searchEdit.text?.toString() != state.search) {
            syncingControls = true
            binding.searchEdit.setText(state.search)
            syncingControls = false
        }

        adapter.submitList(state.items)
        binding.addTripButton.isVisible = state.role == UserRole.CAPTAIN
        binding.clearFiltersButton.isVisible = state.hasActiveControls
        binding.resultCount.isVisible = !state.isLoading
        binding.resultCount.text = if (state.resultCount == 1) {
            getString(R.string.trip_result_count_one)
        } else {
            getString(R.string.trip_result_count, state.resultCount)
        }

        val hasSheetControls = state.status != null ||
            state.departureFromText.isNotBlank() ||
            state.departureToText.isNotBlank() ||
            state.vesselId != null ||
            state.sort != TripSort.DEPARTURE_NEWEST
        binding.filterBadge.isVisible = hasSheetControls
        binding.filterButton.contentDescription = getString(
            if (hasSheetControls) {
                R.string.trip_filter_button_description_active
            } else {
                R.string.trip_filter_button_description
            },
        )
        val summaryParts = buildList {
            state.status?.let { add(getString(tripStatusLabelRes(it))) }
            state.vesselOptions.firstOrNull { it.id == state.vesselId }?.name?.let(::add)
            if (state.departureFromText.isNotBlank()) add(state.departureFromText)
            if (state.departureToText.isNotBlank()) add(state.departureToText)
        }
        binding.filterSummaryText.isVisible = summaryParts.isNotEmpty()
        if (summaryParts.isNotEmpty()) {
            binding.filterSummaryText.text = getString(
                R.string.trip_filters_summary,
                summaryParts.joinToString(getString(R.string.trip_filter_summary_divider)),
            )
        }

        val screenState = when {
            state.isLoading -> ScreenState.Loading
            state.isEmpty || state.hasNoResults -> ScreenState.Empty
            else -> ScreenState.Content(Unit)
        }
        binding.tripList.isVisible = screenState is ScreenState.Content
        if (state.hasNoResults) {
            binding.tripStateView.render(
                screenState,
                emptyTitleRes = R.string.trip_no_results_title,
                emptyMessageRes = R.string.trip_no_results_message,
            )
        } else {
            binding.tripStateView.render(
                screenState,
                emptyTitleRes = R.string.trip_empty_title,
                emptyMessageRes = R.string.trip_empty_message,
            )
        }
        renderSheet(state)
    }

    private fun showFilterSheet() {
        val dialog = BottomSheetDialog(requireContext())
        val sheet = DialogTripFiltersBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)
        filterSheet = dialog
        sheetBinding = sheet

        sheet.statusAllButton.setOnClickListener { viewModel.onStatusSelected(null) }
        sheet.statusDraftButton.setOnClickListener { viewModel.onStatusSelected(TripStatus.DRAFT) }
        sheet.statusActiveButton.setOnClickListener { viewModel.onStatusSelected(TripStatus.ACTIVE) }
        sheet.statusSubmittedButton.setOnClickListener { viewModel.onStatusSelected(TripStatus.SUBMITTED) }
        sheet.sortNewestButton.setOnClickListener { viewModel.onSortSelected(TripSort.DEPARTURE_NEWEST) }
        sheet.sortOldestButton.setOnClickListener { viewModel.onSortSelected(TripSort.DEPARTURE_OLDEST) }
        sheet.sortRecentButton.setOnClickListener { viewModel.onSortSelected(TripSort.RECENTLY_UPDATED) }
        sheet.vesselFilterDropdown.setOnItemClickListener { _, _, position, _ ->
            if (!syncingControls) {
                val vesselId = if (position == 0) {
                    null
                } else {
                    viewModel.state.value.vesselOptions.getOrNull(position - 1)?.id
                }
                viewModel.onVesselSelected(vesselId)
            }
        }
        sheet.fromEdit.setOnClickListener { pickDate(from = true) }
        sheet.toEdit.setOnClickListener { pickDate(from = false) }
        sheet.fromLayout.setEndIconOnClickListener { viewModel.onDepartureFromChanged("") }
        sheet.toLayout.setEndIconOnClickListener { viewModel.onDepartureToChanged("") }
        sheet.sheetClearFiltersButton.setOnClickListener { viewModel.clearFilters() }
        sheet.sheetApplyButton.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener {
            if (filterSheet === dialog) {
                filterSheet = null
                sheetBinding = null
            }
        }
        renderSheet(viewModel.state.value)
        dialog.show()
    }

    private fun renderSheet(state: TripListUiState) {
        val sheet = sheetBinding ?: return
        syncingControls = true
        try {
            if (sheet.fromEdit.text?.toString() != state.departureFromText) {
                sheet.fromEdit.setText(state.departureFromText)
            }
            if (sheet.toEdit.text?.toString() != state.departureToText) {
                sheet.toEdit.setText(state.departureToText)
            }
            sheet.fromLayout.showFieldError(state.errors["departureFrom"])
            sheet.toLayout.showFieldError(state.errors["departureTo"])
            sheet.fromLayout.isEndIconVisible = state.departureFromText.isNotBlank()
            sheet.toLayout.isEndIconVisible = state.departureToText.isNotBlank()

            sheet.statusAllButton.isChecked = state.status == null
            sheet.statusDraftButton.isChecked = state.status == TripStatus.DRAFT
            sheet.statusActiveButton.isChecked = state.status == TripStatus.ACTIVE
            sheet.statusSubmittedButton.isChecked = state.status == TripStatus.SUBMITTED
            sheet.sortNewestButton.isChecked = state.sort == TripSort.DEPARTURE_NEWEST
            sheet.sortOldestButton.isChecked = state.sort == TripSort.DEPARTURE_OLDEST
            sheet.sortRecentButton.isChecked = state.sort == TripSort.RECENTLY_UPDATED

            val filterOptions = listOf(getString(R.string.trip_filter_all_vessels)) +
                state.vesselOptions.map { it.name }
            sheet.vesselFilterDropdown.setAdapter(
                ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, filterOptions),
            )
            val selectedFilterName = state.vesselOptions
                .firstOrNull { it.id == state.vesselId }?.name
                ?: getString(R.string.trip_filter_all_vessels)
            if (sheet.vesselFilterDropdown.text?.toString() != selectedFilterName) {
                sheet.vesselFilterDropdown.setText(selectedFilterName, false)
            }
            sheet.sheetClearFiltersButton.isEnabled = state.hasActiveControls
            sheet.sheetApplyButton.text = resources.getQuantityString(
                R.plurals.trip_filters_apply_count,
                state.resultCount,
                state.resultCount,
            )
        } finally {
            syncingControls = false
        }
    }

    private fun pickDate(from: Boolean) {
        val existingText = if (from) {
            viewModel.state.value.departureFromText
        } else {
            viewModel.state.value.departureToText
        }
        val utc = TimeZone.getTimeZone("UTC")
        val calendar = Calendar.getInstance(utc)
        FormParsers.parseUtcDateMillis(existingText)?.let { calendar.timeInMillis = it }
        val picker = DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                val picked = Calendar.getInstance(utc).apply {
                    clear()
                    set(year, month, day, 0, 0, 0)
                }
                val text = FormParsers.formatUtcDate(picked.timeInMillis)
                if (from) viewModel.onDepartureFromChanged(text) else viewModel.onDepartureToChanged(text)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH),
        )
        picker.show()
    }

    private fun openDetail(item: TripListItem) {
        findNavController().navigateSingleTop(
            R.id.tripDetailFragment,
            bundleOf(TripDetailFragment.ARG_TRIP_ID to item.trip.id),
        )
    }

    override fun onDestroyView() {
        filterSheet?.dismiss()
        filterSheet = null
        sheetBinding = null
        binding.tripList.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
