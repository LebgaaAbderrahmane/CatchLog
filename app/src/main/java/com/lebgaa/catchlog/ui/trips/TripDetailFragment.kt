package com.lebgaa.catchlog.ui.trips

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentTripDetailBinding
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.report.ReportCsvWriter
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.common.DisplayFormat
import com.lebgaa.catchlog.ui.common.FormParsers
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.entries.EntryAdapter
import com.lebgaa.catchlog.ui.entries.EntryEditorFragment
import com.lebgaa.catchlog.ui.entries.EntryListItem
import com.lebgaa.catchlog.ui.entries.EntryType
import com.lebgaa.catchlog.ui.entries.addRes
import com.lebgaa.catchlog.ui.entries.mapEntryItems
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import com.lebgaa.catchlog.ui.sync.SyncText
import com.lebgaa.catchlog.ui.sync.SyncViewModel
import kotlinx.coroutines.launch

class TripDetailFragment : Fragment() {

    private var _binding: FragmentTripDetailBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val tripId: String get() = requireArguments().getString(ARG_TRIP_ID).orEmpty()

    private var selectedTab = TAB_INFO
    private val entryAdapter = EntryAdapter(::openEntry)

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> handleExportUri(uri) }

    private val viewModel: TripDetailViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        TripDetailViewModel.factory(
            container.tripRepository,
            container.vesselRepository,
            container.reportRepository,
            container.membershipProvider,
            tripId,
            syncRepository = container.syncRepository,
            tripEntryRepository = container.tripEntryRepository,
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
        _binding = FragmentTripDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selectedTab = savedInstanceState?.getInt(KEY_SELECTED_TAB, TAB_INFO)
            ?: arguments?.getInt(KEY_SELECTED_TAB, TAB_INFO)
            ?: TAB_INFO

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.toolbar.inflateMenu(R.menu.menu_trip_detail)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.editButton -> {
                    openEditor()
                    true
                }

                R.id.exportButton, R.id.exportMenuButton -> {
                    viewModel.createExport()
                    true
                }

                R.id.deleteButton -> {
                    confirmDelete()
                    true
                }

                else -> false
            }
        }

        binding.swipeRefresh.setOnRefreshListener { syncViewModel.syncNow() }
        binding.detailEntriesList.layoutManager = LinearLayoutManager(requireContext())
        binding.detailEntriesList.adapter = entryAdapter
        binding.detailAddEntryButton.setOnClickListener { openEntry(null) }

        binding.tripTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                selectedTab = tab.position.coerceIn(TAB_INFO, TAB_SALES)
                arguments?.putInt(KEY_SELECTED_TAB, selectedTab)
                render(viewModel.state.value)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit

            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        if (selectedTab != TAB_INFO) {
            binding.tripTabs.getTabAt(selectedTab)?.select()
        }
        showTab(selectedTab)

        binding.startButton.setOnClickListener { viewModel.startTrip() }
        binding.submitButton.setOnClickListener { viewModel.submitTrip() }
        binding.keepLocalButton.setOnClickListener { viewModel.keepLocalConflict() }
        binding.useServerButton.setOnClickListener { confirmUseServer() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            TripDetailEvent.Deleted -> findNavController().navigateUp()
                            is TripDetailEvent.ExportReady -> exportLauncher.launch(event.fileName)
                            is TripDetailEvent.ConflictResolved -> Snackbar.make(
                                binding.root,
                                if (event.resolution == ConflictResolution.KEEP_LOCAL) {
                                    R.string.trip_conflict_resolved_local
                                } else {
                                    R.string.trip_conflict_resolved_server
                                },
                                Snackbar.LENGTH_LONG,
                            ).show()
                        }
                    }
                }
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_SELECTED_TAB, selectedTab)
        super.onSaveInstanceState(outState)
    }

    private fun render(state: TripDetailUiState) {
        val trip = state.trip
        binding.detailStateView.render(
            when {
                state.isLoading -> ScreenState.Loading
                trip == null -> ScreenState.Error(R.string.trip_not_found)
                else -> ScreenState.Content(Unit)
            },
        )
        binding.tripContent.isVisible = trip != null && !state.isLoading
        if (trip == null) {
            binding.bottomActionBar.isVisible = false
            renderToolbarMenu(state, null)
            return
        }
        renderTrip(trip, state)
        renderConflict(trip, state)
        renderSummary(state.summary)
        renderToolbarMenu(state, trip)
        renderTabContent(state)
    }

    private fun renderConflict(trip: Trip, state: TripDetailUiState) {
        binding.conflictSection.isVisible = state.hasConflict
        if (!state.hasConflict) return

        val localEdit = FormParsers.formatUtcDateTime(trip.localUpdatedAt)
        val serverBase = trip.remoteUpdatedAt?.let { FormParsers.formatUtcDateTime(it) }
            ?: getString(R.string.trip_conflict_no_server_base)
        binding.conflictMessage.text = getString(
            R.string.trip_conflict_message,
            localEdit,
            serverBase,
        )
        binding.conflictOwnerNotice.isVisible = !state.isAssignedCaptain
        binding.conflictActions.isVisible = state.isAssignedCaptain
        binding.keepLocalButton.isEnabled =
            state.canKeepLocalConflict && !state.isResolvingConflict
        binding.useServerButton.isEnabled =
            state.canUseServerConflict && !state.isResolvingConflict
        binding.conflictProgress.isVisible = state.isResolvingConflict
        binding.conflictError.isVisible = state.conflictErrorRes != null
        state.conflictErrorRes?.let { binding.conflictError.setText(it) }
    }

    private fun renderTrip(trip: Trip, state: TripDetailUiState) {
        binding.tripReference.text = getString(R.string.trip_reference_value, trip.tripReference)
        binding.tripStatus.text = getString(tripStatusLabelRes(trip.status))
        binding.tripCaptain.text = getString(R.string.trip_captain_value, trip.captainNameSnapshot)
        binding.tripVessel.text = getString(R.string.trip_vessel_value, state.vesselName ?: trip.vesselId)
        binding.tripDeparture.text = getString(
            R.string.trip_departure_value,
            FormParsers.formatUtcDateTime(trip.departureAt),
        )
        binding.tripReturn.isVisible = trip.returnAt != null
        trip.returnAt?.let {
            binding.tripReturn.text = getString(R.string.trip_return_value, FormParsers.formatUtcDateTime(it))
        }
        binding.tripArea.isVisible = !trip.generalArea.isNullOrBlank()
        trip.generalArea?.let { binding.tripArea.text = getString(R.string.trip_area_value, it) }
        binding.tripNotes.isVisible = !trip.notes.isNullOrBlank()
        trip.notes?.let { binding.tripNotes.text = getString(R.string.trip_notes_value, it) }
        binding.tripSubmitted.isVisible = trip.status == TripStatus.SUBMITTED
        trip.submittedAt?.let {
            binding.tripSubmitted.text = getString(R.string.trip_submitted_value, FormParsers.formatUtcDateTime(it))
        }

        val readOnlyRes = when {
            trip.status == TripStatus.SUBMITTED -> R.string.trip_read_only_submitted
            state.membership?.role == UserRole.OWNER -> R.string.trip_read_only_owner
            else -> null
        }
        binding.tripReadOnlyNotice.isVisible = readOnlyRes != null
        readOnlyRes?.let { binding.tripReadOnlyNotice.setText(it) }

        binding.detailError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.detailError.setText(it) }

        binding.exportProgress.isVisible = state.isExporting
        binding.exportError.isVisible = state.exportErrorRes != null
        state.exportErrorRes?.let { binding.exportError.setText(it) }

        val bottomVisible = state.canStart || state.canSubmit
        binding.bottomActionBar.isVisible = bottomVisible
        binding.startButton.isVisible = state.canStart
        binding.submitButton.isVisible = state.canSubmit
        binding.startButton.isEnabled = !state.isMutating && !state.isResolvingConflict
        binding.submitButton.isEnabled = !state.isMutating && !state.isResolvingConflict
        binding.actionProgress.isVisible = state.isMutating
        binding.startButton.setText(
            if (state.isMutating && state.canStart) R.string.trip_starting else R.string.trip_start,
        )
        binding.submitButton.setText(
            if (state.isMutating && state.canSubmit) R.string.trip_submitting else R.string.trip_submit,
        )
    }

    private fun renderToolbarMenu(state: TripDetailUiState, trip: Trip?) {
        val menu = binding.toolbar.menu
        val exportAction = menu.findItem(R.id.exportButton)
        val overflow = menu.findItem(R.id.tripMenu)
        val editItem = menu.findItem(R.id.editButton)
        val exportItem = menu.findItem(R.id.exportMenuButton)
        val deleteItem = menu.findItem(R.id.deleteButton)
        if (trip == null) {
            exportAction?.isVisible = false
            overflow?.isVisible = false
            return
        }
        val isCaptainRole = state.membership?.role == UserRole.CAPTAIN
        exportAction?.isVisible = !isCaptainRole
        exportAction?.isEnabled = !state.isExporting && !state.isMutating
        overflow?.isVisible = isCaptainRole
        overflow?.isEnabled = true
        editItem?.isVisible = state.canEdit
        editItem?.isEnabled = !state.isMutating && !state.isResolvingConflict
        exportItem?.isVisible = true
        exportItem?.isEnabled = !state.isExporting && !state.isMutating
        deleteItem?.isVisible = state.canDelete
        deleteItem?.isEnabled = !state.isMutating && !state.isResolvingConflict
    }

    private fun renderSummary(summary: TripFinancialSummary?) {
        binding.financeSection.isVisible = summary != null
        if (summary == null) return
        binding.financeRevenue.text = getString(
            R.string.trip_finance_revenue,
            DisplayFormat.formatMoneyMinor(summary.totalRevenueMinor, summary.currencyCode),
        )
        binding.financeCosts.text = getString(
            R.string.trip_finance_costs,
            DisplayFormat.formatMoneyMinor(summary.totalOperatingCostMinor, summary.currencyCode),
        )
        binding.financeResult.text = DisplayFormat.formatMoneyMinor(
            summary.estimatedResultMinor,
            summary.currencyCode,
        )
        binding.financeCounts.text = getString(
            R.string.trip_finance_counts,
            summary.catchCount,
            summary.expenseCount,
            summary.saleCount,
            DisplayFormat.formatWeightKilograms(summary.totalCatchWeightGrams),
        )
    }

    private fun renderTabContent(state: TripDetailUiState) {
        showTab(selectedTab)
        if (selectedTab == TAB_INFO) {
            entryAdapter.submitList(emptyList())
            return
        }
        val type = tabEntryType(selectedTab)
        val items = mapEntryItems(
            state.entries,
            type,
            state.summary?.currencyCode.orEmpty(),
        )
        entryAdapter.submitList(items)
        val isEmpty = !state.isLoading && items.isEmpty()
        binding.detailEntriesList.isVisible = items.isNotEmpty()
        binding.detailEntriesEmptyTitle.isVisible = isEmpty
        binding.detailEntriesEmptyMessage.isVisible = isEmpty
        if (isEmpty) {
            binding.detailEntriesEmptyTitle.setText(emptyTitleRes(type))
            binding.detailEntriesEmptyMessage.setText(emptyMessageRes(type))
        }
        binding.detailAddEntryButton.isVisible = state.canEditEntries
        binding.detailAddEntryButton.setText(addRes(type))
    }

    private fun showTab(tabIndex: Int) {
        val index = tabIndex.coerceIn(TAB_INFO, TAB_SALES)
        binding.tabInfoContent.isVisible = index == TAB_INFO
        binding.tabEntriesContent.isVisible = index != TAB_INFO
    }

    private fun tabEntryType(tabIndex: Int): EntryType = when (tabIndex) {
        TAB_EXPENSES -> EntryType.EXPENSE
        TAB_SALES -> EntryType.SALE
        else -> EntryType.CATCH
    }

    private fun emptyTitleRes(type: EntryType): Int = when (type) {
        EntryType.CATCH -> R.string.entries_catches_empty_title
        EntryType.EXPENSE -> R.string.entries_expenses_empty_title
        EntryType.SALE -> R.string.entries_sales_empty_title
    }

    private fun emptyMessageRes(type: EntryType): Int = when (type) {
        EntryType.CATCH -> R.string.entries_catches_empty_message
        EntryType.EXPENSE -> R.string.entries_expenses_empty_message
        EntryType.SALE -> R.string.entries_sales_empty_message
    }

    private fun openEditor() {
        findNavController().navigateSingleTop(
            R.id.tripEditorFragment,
            bundleOf(TripEditorFragment.ARG_TRIP_ID to tripId),
        )
    }

    private fun openEntry(item: EntryListItem?) {
        if (selectedTab == TAB_INFO) return
        val type = tabEntryType(selectedTab)
        findNavController().navigateSingleTop(
            R.id.entryEditorFragment,
            bundleOf(
                EntryEditorFragment.ARG_TRIP_ID to tripId,
                EntryEditorFragment.ARG_ENTRY_TYPE to type.name,
                EntryEditorFragment.ARG_ENTRY_ID to item?.id.orEmpty(),
            ),
        )
    }

    private fun handleExportUri(uri: Uri?) {
        if (uri == null) {
            viewModel.clearPendingExport()
            viewLifecycleOwner.lifecycleScope.launch {
                Snackbar.make(binding.root, R.string.trip_export_cancelled, Snackbar.LENGTH_SHORT).show()
            }
            return
        }
        val csv = viewModel.pendingExportCsv()
        if (csv == null) {
            viewModel.onExportWriteFinished(false)
            return
        }
        val resolver = requireContext().applicationContext.contentResolver
        viewModel.setExporting(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = ReportCsvWriter.write(csv) { resolver.openOutputStream(uri) }
            viewModel.clearPendingExport()
            viewModel.onExportWriteFinished(ok)
            Snackbar.make(
                binding.root,
                if (ok) R.string.trip_export_success else R.string.trip_export_failed,
                Snackbar.LENGTH_SHORT,
            ).show()
        }
    }

    private fun confirmUseServer() {
        ConfirmationDialog.show(
            context = requireContext(),
            titleRes = R.string.trip_conflict_use_server_title,
            messageRes = R.string.trip_conflict_use_server_message,
            confirmRes = R.string.trip_conflict_use_server_confirm,
            onConfirm = { viewModel.useServerConflict() },
        )
    }

    private fun confirmDelete() {
        val trip = viewModel.state.value.trip ?: return
        ConfirmationDialog.show(
            context = requireContext(),
            titleRes = R.string.trip_delete_title,
            messageRes = R.string.trip_delete_message,
            confirmRes = R.string.trip_delete_confirm,
            messageArgs = arrayOf(trip.tripReference),
            onConfirm = { viewModel.deleteTrip() },
        )
    }

    override fun onDestroyView() {
        binding.detailEntriesList.adapter = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
        private const val KEY_SELECTED_TAB = "selectedTab"
        private const val TAB_INFO = 0
        private const val TAB_CATCHES = 1
        private const val TAB_EXPENSES = 2
        private const val TAB_SALES = 3
    }
}
