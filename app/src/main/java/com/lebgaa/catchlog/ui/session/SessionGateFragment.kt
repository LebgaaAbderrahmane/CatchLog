package com.lebgaa.catchlog.ui.session

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.fragment.app.Fragment
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.FragmentSessionGateBinding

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
        setSplashSystemBars(isSplash = true)
        if (savedInstanceState == null && ValueAnimator.areAnimatorsEnabled()) {
            animateBrandEntrance()
        } else {
            showBrandImmediately()
        }
    }

    private fun animateBrandEntrance() {
        binding.splashLogo.alpha = 0f
        binding.splashLogo.scaleX = 0.84f
        binding.splashLogo.scaleY = 0.84f
        binding.splashTitle.alpha = 0f
        binding.splashTitle.translationY = 10f
        binding.splashTagline.alpha = 0f
        binding.splashProgress.alpha = 0f
        binding.splashLoadingText.alpha = 0f

        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(binding.splashLogo, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(binding.splashLogo, View.SCALE_X, 0.84f, 1f),
                ObjectAnimator.ofFloat(binding.splashLogo, View.SCALE_Y, 0.84f, 1f),
                ObjectAnimator.ofFloat(binding.splashTitle, View.ALPHA, 0f, 1f).apply {
                    startDelay = 150L
                },
                ObjectAnimator.ofFloat(binding.splashTitle, View.TRANSLATION_Y, 10f, 0f).apply {
                    startDelay = 150L
                },
                ObjectAnimator.ofFloat(binding.splashTagline, View.ALPHA, 0f, 1f).apply {
                    startDelay = 260L
                },
                ObjectAnimator.ofFloat(binding.splashProgress, View.ALPHA, 0f, 1f).apply {
                    startDelay = 350L
                },
                ObjectAnimator.ofFloat(binding.splashLoadingText, View.ALPHA, 0f, 1f).apply {
                    startDelay = 350L
                },
            )
            duration = 420L
            interpolator = DecelerateInterpolator(1.7f)
            start()
        }
    }

    private fun showBrandImmediately() {
        binding.splashLogo.alpha = 1f
        binding.splashLogo.scaleX = 1f
        binding.splashLogo.scaleY = 1f
        binding.splashTitle.alpha = 1f
        binding.splashTitle.translationY = 0f
        binding.splashTagline.alpha = 1f
        binding.splashProgress.alpha = 1f
        binding.splashLoadingText.alpha = 1f
    }

    @Suppress("DEPRECATION")
    private fun setSplashSystemBars(isSplash: Boolean) {
        val window = requireActivity().window
        val systemBarColor = ContextCompat.getColor(
            requireContext(),
            if (isSplash) R.color.catchlog_primary else R.color.catchlog_background,
        )
        window.statusBarColor = systemBarColor
        window.navigationBarColor = systemBarColor
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isSplash
            isAppearanceLightNavigationBars = !isSplash
        }
    }

    override fun onDestroyView() {
        setSplashSystemBars(isSplash = false)
        super.onDestroyView()
        _binding = null
    }
}
