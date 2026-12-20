package com.lebgaa.catchlog.ui.trips

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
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
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class TripListFragment : Fragment() {

    private var _binding: FragmentTripListBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val adapter = TripAdapter(::openDetail)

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
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: TripListUiState) {
        adapter.submitList(state.items)
        binding.addTripButton.isVisible = state.role == UserRole.CAPTAIN
        val screenState = when {
            state.isLoading -> ScreenState.Loading
            state.items.isEmpty() -> ScreenState.Empty
            else -> ScreenState.Content(Unit)
        }
        binding.tripList.isVisible = screenState is ScreenState.Content
        binding.tripStateView.render(screenState)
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
