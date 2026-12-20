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
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentTripDetailBinding
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.common.DisplayFormat
import com.lebgaa.catchlog.ui.common.FormParsers
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.report.ReportCsvWriter
import com.lebgaa.catchlog.ui.entries.EntryListFragment
import com.lebgaa.catchlog.ui.entries.EntryType
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class TripDetailFragment : Fragment() {

    private var _binding: FragmentTripDetailBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val tripId: String get() = requireArguments().getString(ARG_TRIP_ID).orEmpty()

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
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.editButton.setOnClickListener {
            findNavController().navigateSingleTop(
                R.id.tripEditorFragment,
                bundleOf(TripEditorFragment.ARG_TRIP_ID to tripId),
            )
        }
        binding.deleteButton.setOnClickListener { confirmDelete() }
        binding.startButton.setOnClickListener { viewModel.startTrip() }
        binding.submitButton.setOnClickListener { viewModel.submitTrip() }
        binding.exportButton.setOnClickListener { viewModel.createExport() }
        binding.keepLocalButton.setOnClickListener { viewModel.keepLocalConflict() }
        binding.useServerButton.setOnClickListener { confirmUseServer() }
        binding.catchesButton.setOnClickListener {
            findNavController().navigateSingleTop(
                R.id.entryListFragment,
                bundleOf(
                    EntryListFragment.ARG_TRIP_ID to tripId,
                    EntryListFragment.ARG_ENTRY_TYPE to EntryType.CATCH.name,
                ),
            )
        }
        binding.expensesButton.setOnClickListener {
            findNavController().navigateSingleTop(
                R.id.entryListFragment,
                bundleOf(
                    EntryListFragment.ARG_TRIP_ID to tripId,
                    EntryListFragment.ARG_ENTRY_TYPE to EntryType.EXPENSE.name,
                ),
            )
        }
        binding.salesButton.setOnClickListener {
            findNavController().navigateSingleTop(
                R.id.entryListFragment,
                bundleOf(
                    EntryListFragment.ARG_TRIP_ID to tripId,
                    EntryListFragment.ARG_ENTRY_TYPE to EntryType.SALE.name,
                ),
            )
        }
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
            }
        }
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
        if (trip == null) return
        renderTrip(trip, state)
        renderConflict(trip, state)
        renderSummary(state.summary)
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
        binding.tripSyncState.setText(TripSyncStatusText.labelRes(trip.syncState))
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

        binding.editButton.isVisible = state.canEdit
        binding.deleteButton.isVisible = state.canDelete
        binding.startButton.isVisible = state.canStart
        binding.submitButton.isVisible = state.canSubmit
        binding.editButton.isEnabled = !state.isMutating && !state.isResolvingConflict
        binding.deleteButton.isEnabled = !state.isMutating && !state.isResolvingConflict
        binding.startButton.isEnabled = !state.isMutating && !state.isResolvingConflict
        binding.submitButton.isEnabled = !state.isMutating && !state.isResolvingConflict
        binding.actionProgress.isVisible = state.isMutating
        binding.startButton.setText(
            if (state.isMutating && state.canStart) R.string.trip_starting else R.string.trip_start,
        )
        binding.submitButton.setText(
            if (state.isMutating && state.canSubmit) R.string.trip_submitting else R.string.trip_submit,
        )
        binding.deleteButton.setText(
            if (state.isMutating && state.canDelete) R.string.trip_deleting else R.string.trip_delete,
        )

        binding.detailError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.detailError.setText(it) }

        binding.exportButton.isEnabled = !state.isExporting && !state.isMutating
        binding.exportButton.setText(
            if (state.isExporting) R.string.trip_exporting else R.string.trip_export_csv,
        )
        binding.exportProgress.isVisible = state.isExporting
        binding.exportError.isVisible = state.exportErrorRes != null
        state.exportErrorRes?.let { binding.exportError.setText(it) }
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
        binding.financeResult.text = getString(
            R.string.trip_finance_result,
            DisplayFormat.formatMoneyMinor(summary.estimatedResultMinor, summary.currencyCode),
        )
        binding.financeCounts.text = getString(
            R.string.trip_finance_counts,
            summary.catchCount,
            summary.expenseCount,
            summary.saleCount,
            DisplayFormat.formatWeightKilograms(summary.totalCatchWeightGrams),
        )
        binding.catchesButton.text = getString(R.string.trip_catches_button, summary.catchCount)
        binding.expensesButton.text = getString(R.string.trip_expenses_button, summary.expenseCount)
        binding.salesButton.text = getString(R.string.trip_sales_button, summary.saleCount)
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
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}
