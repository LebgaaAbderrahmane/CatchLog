package com.lebgaa.catchlog.ui.vessels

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
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentVesselDetailBinding
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class VesselDetailFragment : Fragment() {

    private var _binding: FragmentVesselDetailBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val vesselId: String get() = requireArguments().getString(ARG_VESSEL_ID).orEmpty()

    private val viewModel: VesselDetailViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        VesselDetailViewModel.factory(container.vesselRepository, container.membershipProvider, vesselId)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentVesselDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.editButton.setOnClickListener {
            findNavController().navigateSingleTop(
                R.id.vesselEditorFragment,
                bundleOf(VesselEditorFragment.ARG_VESSEL_ID to vesselId),
            )
        }
        binding.deleteButton.setOnClickListener { confirmDelete() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.events.collect { event ->
                        if (event == VesselDetailEvent.Deleted) findNavController().navigateUp()
                    }
                }
            }
        }
    }

    private fun render(state: VesselDetailUiState) {
        val vessel = state.vessel
        val isOwner = state.role == UserRole.OWNER
        binding.detailStateView.render(
            when {
                state.isLoading -> ScreenState.Loading
                vessel == null -> ScreenState.Error(R.string.vessel_error_not_found)
                else -> ScreenState.Content(Unit)
            },
        )
        binding.vesselContent.isVisible = vessel != null && !state.isLoading
        binding.actionRow.isVisible = vessel != null && isOwner
        if (vessel != null) {
            binding.vesselName.text = vessel.name
            binding.vesselRegistration.text =
                vessel.registrationNumber ?: getString(R.string.vessel_no_registration)
            binding.vesselNotes.text = vessel.notes ?: getString(R.string.vessel_no_notes)
        }
        binding.detailError.isVisible = state.errorRes != null
        state.errorRes?.let { binding.detailError.setText(it) }
        binding.deleteButton.isEnabled = !state.isDeleting
        binding.editButton.isEnabled = !state.isDeleting
        binding.deleteButton.setText(
            if (state.isDeleting) R.string.vessel_deleting else R.string.vessel_delete,
        )
    }

    private fun confirmDelete() {
        val vessel = viewModel.state.value.vessel ?: return
        ConfirmationDialog.show(
            context = requireContext(),
            titleRes = R.string.vessel_delete_title,
            messageRes = R.string.vessel_delete_message,
            confirmRes = R.string.vessel_delete_confirm,
            messageArgs = arrayOf(vessel.name),
            onConfirm = { viewModel.deleteVessel() },
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_VESSEL_ID = "vesselId"
    }
}
