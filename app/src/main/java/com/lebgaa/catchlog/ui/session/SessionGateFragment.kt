package com.lebgaa.catchlog.ui.session

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentSessionGateBinding
import com.lebgaa.catchlog.ui.common.ScreenState

class SessionGateFragment : Fragment() {

    private var _binding: FragmentSessionGateBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSessionGateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.sessionStateView.render(ScreenState.Loading)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
