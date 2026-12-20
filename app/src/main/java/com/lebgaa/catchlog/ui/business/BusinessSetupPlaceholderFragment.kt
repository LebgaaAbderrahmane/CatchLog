package com.lebgaa.catchlog.ui.business

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentBusinessSetupPlaceholderBinding
import com.lebgaa.catchlog.ui.main.MainPlaceholderFragment
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop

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
            findNavController().navigateSingleTop(
                R.id.mainPlaceholderFragment,
                bundleOf(MainPlaceholderFragment.ARG_ROLE to MainPlaceholderFragment.ROLE_OWNER),
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
