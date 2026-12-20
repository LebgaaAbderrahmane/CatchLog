package com.lebgaa.catchlog.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentAuthPlaceholderBinding
import com.lebgaa.catchlog.ui.main.MainPlaceholderFragment
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop

class AuthPlaceholderFragment : Fragment() {

    private var _binding: FragmentAuthPlaceholderBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAuthPlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()
        binding.ownerLandingButton.setOnClickListener {
            navController.navigateSingleTop(
                R.id.mainPlaceholderFragment,
                bundleOf(MainPlaceholderFragment.ARG_ROLE to MainPlaceholderFragment.ROLE_OWNER),
            )
        }
        binding.captainLandingButton.setOnClickListener {
            navController.navigateSingleTop(
                R.id.mainPlaceholderFragment,
                bundleOf(MainPlaceholderFragment.ARG_ROLE to MainPlaceholderFragment.ROLE_CAPTAIN),
            )
        }
        binding.businessSetupButton.setOnClickListener {
            navController.navigateSingleTop(R.id.businessSetupPlaceholderFragment)
        }
        binding.sampleFormButton.setOnClickListener {
            navController.navigateSingleTop(R.id.sampleFormFragment)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
