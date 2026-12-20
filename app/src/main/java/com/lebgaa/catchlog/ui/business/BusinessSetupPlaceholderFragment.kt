package com.lebgaa.catchlog.ui.business

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentBusinessSetupPlaceholderBinding
import com.google.android.material.snackbar.Snackbar

class BusinessSetupPlaceholderFragment : Fragment() {

    private var _binding: FragmentBusinessSetupPlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBusinessSetupPlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.continueButton.setOnClickListener {
            Snackbar.make(
                binding.root,
                R.string.nav_business_setup_pending_message,
                Snackbar.LENGTH_SHORT,
            ).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
