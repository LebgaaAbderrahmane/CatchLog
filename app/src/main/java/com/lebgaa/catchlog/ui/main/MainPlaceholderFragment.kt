package com.lebgaa.catchlog.ui.main

import android.os.Bundle
import android.widget.LinearLayout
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
import com.lebgaa.catchlog.databinding.FragmentMainPlaceholderBinding
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import com.lebgaa.catchlog.ui.sync.SyncText
import com.lebgaa.catchlog.ui.trips.TripAdapter
import com.lebgaa.catchlog.ui.trips.TripDetailFragment
import com.lebgaa.catchlog.ui.trips.TripListItem
import com.lebgaa.catchlog.ui.sync.SyncViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainPlaceholderFragment : Fragment() {

    private var _binding: FragmentMainPlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val recentTripsAdapter = TripAdapter { item ->
        findNavController().navigateSingleTop(
            R.id.tripDetailFragment,
            bundleOf(TripDetailFragment.ARG_TRIP_ID to item.trip.id),
        )
    }

    private val syncViewModel: SyncViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        SyncViewModel.factory(
            syncRepository = container.syncRepository,
            connectivityMonitor = container.connectivityMonitor,
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMainPlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isCaptain = arguments?.getString(ARG_ROLE) == ROLE_CAPTAIN
        binding.landingRole.setText(if (isCaptain) R.string.nav_role_label_captain else R.string.nav_role_label_owner)
        binding.landingTitle.setText(if (isCaptain) R.string.nav_captain_landing_title else R.string.nav_owner_landing_title)
        binding.landingMessage.setText(if (isCaptain) R.string.nav_captain_landing_message else R.string.nav_owner_landing_message)
        binding.landingAvatar.text = if (isCaptain) "CA" else "OA"
        binding.toolbar.title = getString(R.string.app_name)
        binding.recentTripsList.layoutManager = LinearLayoutManager(requireContext())
        binding.recentTripsList.adapter = recentTripsAdapter

        binding.tripsButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.tripListFragment)
        }
        binding.vesselsButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.vesselListFragment)
        }
        if (isCaptain) {
            binding.inviteCaptainButton.isVisible = false
            val profileParams = binding.profileButton.layoutParams as LinearLayout.LayoutParams
            profileParams.width = LinearLayout.LayoutParams.MATCH_PARENT
            profileParams.weight = 0f
            profileParams.marginStart = 0
            binding.profileButton.layoutParams = profileParams
        } else {
            binding.inviteCaptainButton.isVisible = true
        }
        binding.inviteCaptainButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.ownerInviteFragment)
        }
        binding.profileButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.profileFragment)
        }
        binding.syncButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.syncPlaceholderFragment)
        }

        val container = (requireContext().applicationContext as CatchLogApplication).container
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    syncViewModel.state.collect { state ->
                        binding.syncSummary.text = SyncText.landingSummary(requireContext(), state)
                    }
                }
                launch {
                    combine(
                        container.tripRepository.observeTrips(TripQuery(sort = TripSort.RECENTLY_UPDATED)),
                        container.vesselRepository.observeVessels(),
                    ) { trips, vessels ->
                        val names = vessels.associate { it.id to it.name }
                        trips.take(3).map { TripListItem(it, names[it.vesselId]) }
                    }.collect { items ->
                        recentTripsAdapter.submitList(items)
                        binding.recentTripsEmpty.isVisible = items.isEmpty()
                        binding.recentTripsList.isVisible = items.isNotEmpty()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        binding.recentTripsList.adapter = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_ROLE = "role"
        const val ROLE_OWNER = "OWNER"
        const val ROLE_CAPTAIN = "CAPTAIN"
    }
}
