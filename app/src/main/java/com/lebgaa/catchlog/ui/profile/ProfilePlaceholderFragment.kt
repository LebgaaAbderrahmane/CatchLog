package com.lebgaa.catchlog.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentProfilePlaceholderBinding
import com.lebgaa.catchlog.ui.common.ConfirmationDialog
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop

class ProfilePlaceholderFragment : Fragment() {

    private var _binding: FragmentProfilePlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentProfilePlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.syncButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.syncPlaceholderFragment)
        }
        binding.confirmationButton.setOnClickListener {
            ConfirmationDialog.show(
                context = requireContext(),
                titleRes = R.string.nav_profile_confirmation_title,
                messageRes = R.string.nav_profile_confirmation_message,
                confirmRes = R.string.nav_profile_confirmation_confirm,
                onConfirm = {
                    Snackbar.make(
                        binding.root,
                        R.string.nav_profile_confirmation_done,
                        Snackbar.LENGTH_SHORT,
                    ).show()
                },
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
