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
import androidx.recyclerview.widget.LinearLayoutManager
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentVesselListBinding
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class VesselListFragment : Fragment() {

    private var _binding: FragmentVesselListBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val adapter = VesselAdapter(::openDetail)

    private val viewModel: VesselListViewModel by viewModels {
        val container = (requireContext().applicationContext as CatchLogApplication).container
        VesselListViewModel.factory(container.vesselRepository, container.membershipProvider)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentVesselListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.vesselList.layoutManager = LinearLayoutManager(requireContext())
        binding.vesselList.setHasFixedSize(true)
        binding.vesselList.adapter = adapter
        binding.addVesselButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.vesselEditorFragment)
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: VesselListUiState) {
        adapter.submitList(state.vessels)
        binding.addVesselButton.isVisible = state.role == UserRole.OWNER
        val screenState = when {
            state.isLoading -> ScreenState.Loading
            state.vessels.isEmpty() -> ScreenState.Empty
            else -> ScreenState.Content(Unit)
        }
        binding.vesselList.isVisible = screenState is ScreenState.Content
        binding.vesselStateView.render(
            screenState,
            emptyTitleRes = R.string.vessels_empty_title,
            emptyMessageRes = R.string.vessels_empty_message,
        )
    }

    private fun openDetail(vesselId: String) {
        findNavController().navigateSingleTop(
            R.id.vesselDetailFragment,
            bundleOf(VesselDetailFragment.ARG_VESSEL_ID to vesselId),
        )
    }

    private fun openDetail(vessel: com.lebgaa.catchlog.domain.model.Vessel) = openDetail(vessel.id)

    override fun onDestroyView() {
        binding.vesselList.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
