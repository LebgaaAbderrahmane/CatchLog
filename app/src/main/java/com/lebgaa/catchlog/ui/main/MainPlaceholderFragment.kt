package com.lebgaa.catchlog.ui.main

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
import com.google.android.material.snackbar.Snackbar
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentMainPlaceholderBinding
import com.lebgaa.catchlog.databinding.ItemTripBinding
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.DisplayFormat
import com.lebgaa.catchlog.ui.common.FormParsers
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import com.lebgaa.catchlog.ui.sync.SyncText
import com.lebgaa.catchlog.ui.sync.SyncViewModel
import com.lebgaa.catchlog.ui.trips.TripDetailFragment
import com.lebgaa.catchlog.ui.trips.TripListItem
import com.lebgaa.catchlog.ui.trips.bind
import com.lebgaa.catchlog.ui.trips.tripStatusLabelRes
import kotlinx.coroutines.launch

class MainPlaceholderFragment : Fragment() {

    private var _binding: FragmentMainPlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)
    private var renderedRecentTrips: List<HomeTripItem>? = null

    private val viewModel: HomeViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        HomeViewModel.factory(
            tripRepository = container.tripRepository,
            vesselRepository = container.vesselRepository,
            businessRepository = container.businessRepository,
            reportRepository = container.reportRepository,
            authRepository = container.authRepository,
            syncRepository = container.syncRepository,
            pendingChangesRepository = container.pendingChangesRepository,
            connectivityMonitor = container.connectivityMonitor,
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
        binding.landingRole.setText(
            if (isCaptain) R.string.nav_role_label_captain else R.string.nav_role_label_owner,
        )
        binding.landingTitle.setText(
            if (isCaptain) R.string.nav_captain_landing_title else R.string.nav_owner_landing_title,
        )
        binding.swipeRefresh.setOnRefreshListener { syncViewModel.syncNow() }
        binding.homeFeaturedCard.setOnClickListener {
            viewModel.state.value.featuredTrip?.trip?.id?.let(::openTrip)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    syncViewModel.state.collect { state ->
                        binding.swipeRefresh.isRefreshing = state.isSyncing
                    }
                }
                launch {
                    syncViewModel.events.collect { event ->
                        Snackbar.make(
                            binding.root,
                            SyncText.eventMessage(requireContext(), event),
                            Snackbar.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
        }
    }

    private fun render(state: HomeUiState) {
        val isCaptain = arguments?.getString(ARG_ROLE) == ROLE_CAPTAIN
        binding.landingAvatar.text = state.initials
        binding.landingMessage.text = if (state.businessName.isNotBlank()) {
            getString(
                R.string.home_business_summary,
                state.businessName,
                state.currencyCode,
            )
        } else {
            getString(
                if (isCaptain) R.string.nav_captain_landing_message else R.string.nav_owner_landing_message,
            )
        }

        val isOwner = state.role == UserRole.OWNER
        binding.homeMoneyCard.isVisible = isOwner
        if (isOwner) {
            binding.homeMoneyResult.text = DisplayFormat.formatMoneyMinor(
                state.totalEstimatedResultMinor,
                state.currencyCode,
            )
            binding.homeMoneyRevenue.text = getString(
                R.string.trip_finance_revenue,
                DisplayFormat.formatMoneyMinor(state.totalRevenueMinor, state.currencyCode),
            )
            binding.homeMoneyCosts.text = getString(
                R.string.trip_finance_costs,
                DisplayFormat.formatMoneyMinor(state.totalOperatingCostMinor, state.currencyCode),
            )
        }

        binding.statTripsCount.text = state.totalTrips.toString()
        binding.statTripsBreakdown.text = getString(
            R.string.home_stat_trips_breakdown,
            state.draftTrips,
            state.submittedTrips,
        )
        binding.statActiveCount.text = state.activeTrips.toString()
        binding.statVesselsCount.text = state.vesselCount.toString()
        binding.statPendingCount.text = state.pendingCount.toString()

        renderAttention(state)
        renderFeaturedTrip(state)
        renderRecentTrips(state)
        binding.recentTripsEmpty.isVisible = state.totalTrips == 0
    }

    private fun renderRecentTrips(state: HomeUiState) {
        if (state.recentTrips == renderedRecentTrips) return
        renderedRecentTrips = state.recentTrips
        binding.recentTripsList.removeAllViews()
        state.recentTrips.forEach { item ->
            val itemBinding = ItemTripBinding.inflate(
                layoutInflater,
                binding.recentTripsList,
                false,
            )
            itemBinding.bind(TripListItem(item.trip, item.vesselName)) { selected ->
                openTrip(selected.trip.id)
            }
            binding.recentTripsList.addView(itemBinding.root)
        }
    }

    private fun renderAttention(state: HomeUiState) {
        val title: String
        val body: String
        val isError: Boolean
        when {
            !state.isOnline -> {
                title = getString(R.string.home_attention_title_offline)
                body = getString(R.string.home_attention_body_offline)
                isError = false
            }

            state.conflictCount > 0 -> {
                title = getString(R.string.home_attention_title_conflict, state.conflictCount)
                body = getString(R.string.home_attention_body_conflict)
                isError = true
            }

            state.syncStatus.lastError != null -> {
                title = getString(R.string.home_attention_title_error)
                body = getString(SyncText.errorMessageRes(state.syncStatus.lastError))
                isError = true
            }

            state.pendingCount > 0 -> {
                title = getString(R.string.home_attention_title_pending, state.pendingCount)
                body = getString(R.string.home_attention_body_pending)
                isError = false
            }

            else -> {
                binding.homeAttentionCard.isVisible = false
                return
            }
        }
        binding.homeAttentionCard.isVisible = true
        binding.homeAttentionTitle.text = title
        binding.homeAttentionBody.text = body
        binding.homeAttentionCard.setBackgroundResource(
            if (isError) R.drawable.bg_error_card else R.drawable.bg_notice_amber,
        )
    }

    private fun renderFeaturedTrip(state: HomeUiState) {
        val featured = state.featuredTrip
        if (featured == null) {
            binding.homeFeaturedCard.isVisible = false
            return
        }
        binding.homeFeaturedCard.isVisible = true
        val status = featured.trip.status
        binding.homeFeaturedLabel.setText(
            when (status) {
                TripStatus.ACTIVE -> R.string.home_featured_label_active
                TripStatus.DRAFT -> R.string.home_featured_label_draft
                TripStatus.SUBMITTED -> R.string.home_featured_label_submitted
            },
        )
        binding.homeFeaturedReference.text = featured.trip.tripReference
        binding.homeFeaturedStatus.setText(tripStatusLabelRes(status))
        binding.homeFeaturedMeta.text = getString(
            R.string.trip_meta_line,
            FormParsers.formatUtcDateTime(featured.trip.departureAt),
            featured.vesselName ?: featured.trip.captainNameSnapshot,
        )
    }

    private fun openTrip(tripId: String) {
        findNavController().navigateSingleTop(
            R.id.tripDetailFragment,
            bundleOf(TripDetailFragment.ARG_TRIP_ID to tripId),
        )
    }

    override fun onDestroyView() {
        renderedRecentTrips = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_ROLE = "role"
        const val ROLE_OWNER = "OWNER"
        const val ROLE_CAPTAIN = "CAPTAIN"
    }
}
