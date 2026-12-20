package com.lebgaa.catchlog.ui.main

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
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentMainPlaceholderBinding
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import com.lebgaa.catchlog.ui.sync.SyncText
import com.lebgaa.catchlog.ui.sync.SyncViewModel
import kotlinx.coroutines.launch

class MainPlaceholderFragment : Fragment() {

    private var _binding: FragmentMainPlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)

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
        binding.toolbar.title = getString(
            if (isCaptain) R.string.nav_captain_landing_title else R.string.nav_owner_landing_title,
        )

        binding.tripsButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.tripListFragment)
        }
        binding.vesselsButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.vesselListFragment)
        }
        binding.inviteCaptainButton.isVisible = !isCaptain
        binding.inviteCaptainButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.ownerInviteFragment)
        }
        binding.profileButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.profileFragment)
        }
        binding.syncButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.syncPlaceholderFragment)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                syncViewModel.state.collect { state ->
                    binding.syncSummary.text = SyncText.landingSummary(requireContext(), state)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_ROLE = "role"
        const val ROLE_OWNER = "OWNER"
        const val ROLE_CAPTAIN = "CAPTAIN"
    }
}
