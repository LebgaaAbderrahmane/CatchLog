package com.lebgaa.catchlog.ui.trips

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
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentTripListBinding
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.common.onImeNext
import com.lebgaa.catchlog.ui.common.onImeSearch
import com.lebgaa.catchlog.ui.common.showFieldError
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class TripListFragment : Fragment() {

    private var _binding: FragmentTripListBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val adapter = TripAdapter(::openDetail)
    private var syncingControls = false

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
        binding.tripList.adapter = adapter
        binding.addTripButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.tripEditorFragment)
        }
        binding.searchEdit.doAfterTextChanged {
            if (!syncingControls) viewModel.onSearchChanged(it?.toString().orEmpty())
        }
        binding.fromEdit.doAfterTextChanged {
            if (!syncingControls) viewModel.onDepartureFromChanged(it?.toString().orEmpty())
        }
        binding.toEdit.doAfterTextChanged {
            if (!syncingControls) viewModel.onDepartureToChanged(it?.toString().orEmpty())
        }
        binding.searchEdit.onImeSearch()
        binding.fromEdit.onImeNext()
        binding.toEdit.onImeNext()
        binding.statusAllButton.setOnClickListener { viewModel.onStatusSelected(null) }
        binding.statusDraftButton.setOnClickListener { viewModel.onStatusSelected(TripStatus.DRAFT) }
        binding.statusActiveButton.setOnClickListener { viewModel.onStatusSelected(TripStatus.ACTIVE) }
        binding.statusSubmittedButton.setOnClickListener { viewModel.onStatusSelected(TripStatus.SUBMITTED) }
        binding.sortNewestButton.setOnClickListener { viewModel.onSortSelected(TripSort.DEPARTURE_NEWEST) }
        binding.sortOldestButton.setOnClickListener { viewModel.onSortSelected(TripSort.DEPARTURE_OLDEST) }
        binding.sortRecentButton.setOnClickListener { viewModel.onSortSelected(TripSort.RECENTLY_UPDATED) }
        binding.vesselFilterDropdown.setOnItemClickListener { _, _, position, _ ->
            if (!syncingControls) {
                val vesselId = if (position == 0) {
                    null
                } else {
                    viewModel.state.value.vesselOptions.getOrNull(position - 1)?.id
                }
                viewModel.onVesselSelected(vesselId)
            }
        }
        binding.clearFiltersButton.setOnClickListener { viewModel.clearFilters() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: TripListUiState) {
        syncingControls = true
        try {
            if (binding.searchEdit.text?.toString() != state.search) {
                binding.searchEdit.setText(state.search)
            }
            if (binding.fromEdit.text?.toString() != state.departureFromText) {
                binding.fromEdit.setText(state.departureFromText)
            }
            if (binding.toEdit.text?.toString() != state.departureToText) {
                binding.toEdit.setText(state.departureToText)
            }
            binding.fromLayout.showFieldError(state.errors["departureFrom"])
            binding.toLayout.showFieldError(state.errors["departureTo"])

            binding.statusAllButton.isChecked = state.status == null
            binding.statusDraftButton.isChecked = state.status == TripStatus.DRAFT
            binding.statusActiveButton.isChecked = state.status == TripStatus.ACTIVE
            binding.statusSubmittedButton.isChecked = state.status == TripStatus.SUBMITTED
            binding.sortNewestButton.isChecked = state.sort == TripSort.DEPARTURE_NEWEST
            binding.sortOldestButton.isChecked = state.sort == TripSort.DEPARTURE_OLDEST
            binding.sortRecentButton.isChecked = state.sort == TripSort.RECENTLY_UPDATED

            val filterOptions = listOf(getString(R.string.trip_filter_all_vessels)) +
                state.vesselOptions.map { it.name }
            binding.vesselFilterDropdown.setAdapter(
                ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, filterOptions),
            )
            val selectedFilterName = state.vesselOptions
                .firstOrNull { it.id == state.vesselId }?.name
                ?: getString(R.string.trip_filter_all_vessels)
            if (binding.vesselFilterDropdown.text?.toString() != selectedFilterName) {
                binding.vesselFilterDropdown.setText(selectedFilterName, false)
            }
        } finally {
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
    }

    private fun openDetail(item: TripListItem) {
        findNavController().navigateSingleTop(
            R.id.tripDetailFragment,
            bundleOf(TripDetailFragment.ARG_TRIP_ID to item.trip.id),
        )
    }

    override fun onDestroyView() {
        binding.tripList.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
