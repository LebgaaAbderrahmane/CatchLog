package com.lebgaa.catchlog.ui.business

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentBusinessSetupBinding
import com.lebgaa.catchlog.ui.navigation.navigateSingleTop
import kotlinx.coroutines.launch

class BusinessSetupFragment : Fragment() {

    private var _binding: FragmentBusinessSetupBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBusinessSetupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.ownerSetupButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.signupOwnerFragment)
        }
        binding.captainSetupButton.setOnClickListener {
            findNavController().navigateSingleTop(R.id.signupCaptainFragment)
        }
        binding.signOutButton.setOnClickListener {
            val authRepository = (requireContext().applicationContext as CatchLogApplication)
                .container.authRepository
            binding.signOutButton.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                authRepository.logout()
                binding.signOutButton.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
