package com.lebgaa.catchlog.ui.sync

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentSyncPlaceholderBinding
import com.lebgaa.catchlog.ui.common.ScreenState
import com.lebgaa.catchlog.ui.common.ScreenStateView

class SyncPlaceholderFragment : Fragment() {

    private var _binding: FragmentSyncPlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSyncPlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.syncStateView.render(
            state = ScreenState.Offline,
            onRetry = {
                Snackbar.make(
                    binding.root,
                    R.string.nav_sync_retry_message,
                    Snackbar.LENGTH_SHORT,
                ).show()
            },
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
