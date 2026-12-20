package com.lebgaa.catchlog.ui.sync

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.lebgaa.catchlog.databinding.FragmentSyncBinding
import kotlinx.coroutines.launch

class SyncFragment : Fragment() {

    private var _binding: FragmentSyncBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val viewModel: SyncViewModel by viewModels {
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
        _binding = FragmentSyncBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.syncNowButton.setOnClickListener { viewModel.syncNow() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        Snackbar.make(
                            binding.root,
                            SyncText.eventMessage(requireContext(), event),
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
    }

    private fun render(state: SyncUiState) {
        val context = requireContext()
        binding.syncHeadline.setText(SyncText.headlineRes(state))
        binding.syncDetail.text = SyncText.detailText(context, state)

        binding.syncOfflineNotice.isVisible = !state.isOnline
        binding.syncProgress.isVisible = state.isSyncing
        binding.syncNowButton.isEnabled = !state.isSyncing
        binding.syncNowButton.setText(
            if (state.isSyncing) R.string.sync_button_syncing else R.string.sync_now_button,
        )

        binding.syncPendingValue.text = getString(
            R.string.sync_pending_value,
            state.status.pendingCount,
        )
        binding.syncLastSuccessValue.text = state.status.lastSuccessfulSyncAt?.let { last ->
            getString(R.string.sync_last_success_value, SyncText.formatUtcTimestamp(last))
        } ?: getString(R.string.sync_never_synced)

        val conflicts = state.status.conflictTripIds.sorted()
        binding.syncConflictContainer.isVisible = conflicts.isNotEmpty()
        if (conflicts.isNotEmpty()) {
            binding.syncConflictsValue.text = getString(
                R.string.sync_conflicts_value,
                conflicts.joinToString(separator = "\n"),
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
