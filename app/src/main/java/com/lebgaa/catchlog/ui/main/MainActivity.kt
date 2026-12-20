package com.lebgaa.catchlog.ui.main

import android.os.Bundle
import android.os.SystemClock
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.lebgaa.catchlog.AppContainer
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.ActivityMainBinding
import com.lebgaa.catchlog.ui.session.AppSessionRoute
import com.lebgaa.catchlog.ui.session.AppSessionViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var sessionViewModel: AppSessionViewModel
    private var splashReleaseAt = 0L
    private var pendingRoute: AppSessionRoute? = null
    private var splashReleaseJob: Job? = null
    private var currentRole = MainPlaceholderFragment.ROLE_OWNER
    private var suppressBottomNavSelection = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        splashReleaseAt = if (savedInstanceState == null) {
            val minimumHold = (application as CatchLogApplication)
                .container
                .splashMinimumDurationMillis
                .coerceAtLeast(0L)
            SystemClock.elapsedRealtime() + minimumHold
        } else {
            SystemClock.elapsedRealtime()
        }
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val container: AppContainer = (application as CatchLogApplication).container
        sessionViewModel = androidx.lifecycle.ViewModelProvider(
            this,
            AppSessionViewModel.factory(container.authRepository),
        )[AppSessionViewModel::class.java]

        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController
        setupBottomNavigation()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sessionViewModel.observeRoute().collect(::applyRoute)
            }
        }
    }

    private fun applyRoute(route: AppSessionRoute) {
        if (route != AppSessionRoute.Loading && SystemClock.elapsedRealtime() < splashReleaseAt) {
            pendingRoute = route
            if (splashReleaseJob?.isActive != true) {
                splashReleaseJob = lifecycleScope.launch {
                    delay((splashReleaseAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                    val latestRoute = pendingRoute
                    pendingRoute = null
                    if (latestRoute != null) applyRoute(latestRoute)
                }
            }
            return
        }
        val currentId = navController.currentDestination?.id
        when (route) {
            AppSessionRoute.Loading -> Unit
            AppSessionRoute.Auth -> {
                if (currentId in AUTH_DESTINATIONS) return
                navigateAsRoot(R.id.loginFragment)
            }

            AppSessionRoute.OwnerHome -> routeToLanding(MainPlaceholderFragment.ROLE_OWNER)
            AppSessionRoute.CaptainHome -> routeToLanding(MainPlaceholderFragment.ROLE_CAPTAIN)
            AppSessionRoute.MembershipSetup -> {
                if (currentId == R.id.businessSetupFragment) return
                navigateAsRoot(R.id.businessSetupFragment)
            }

            AppSessionRoute.Unassigned -> {
                if (currentId == R.id.profileFragment) return
                navigateAsRoot(R.id.profileFragment)
            }
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (suppressBottomNavSelection) return@setOnItemSelectedListener true
            when (item.itemId) {
                R.id.navHome -> navigateTopLevel(
                    R.id.mainPlaceholderFragment,
                    bundleOf(MainPlaceholderFragment.ARG_ROLE to currentRole),
                )

                R.id.tripsButton -> navigateTopLevel(R.id.tripListFragment)
                R.id.vesselsButton -> navigateTopLevel(R.id.vesselListFragment)
                R.id.profileButton -> navigateTopLevel(R.id.profileFragment)
                else -> return@setOnItemSelectedListener false
            }
            true
        }
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val selectedItem = when (destination.id) {
                R.id.mainPlaceholderFragment -> R.id.navHome
                R.id.tripListFragment -> R.id.tripsButton
                R.id.vesselListFragment -> R.id.vesselsButton
                R.id.profileFragment -> R.id.profileButton
                else -> null
            }
            binding.bottomNavigation.isVisible = selectedItem != null
            if (selectedItem != null && binding.bottomNavigation.selectedItemId != selectedItem) {
                suppressBottomNavSelection = true
                binding.bottomNavigation.selectedItemId = selectedItem
                suppressBottomNavSelection = false
            }
        }
    }

    private fun navigateTopLevel(destinationId: Int, args: Bundle? = null) {
        if (navController.currentDestination?.id == destinationId) return
        if (destinationId == R.id.mainPlaceholderFragment) {
            if (!navController.popBackStack(R.id.mainPlaceholderFragment, false)) {
                navigateAsRoot(R.id.mainPlaceholderFragment, args)
            }
            return
        }
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.mainPlaceholderFragment, false)
            .setLaunchSingleTop(true)
            .build()
        navController.navigate(destinationId, args, options)
    }

    private fun routeToLanding(role: String) {
        currentRole = role
        val current = navController.currentDestination
        when (current?.id) {
            R.id.mainPlaceholderFragment -> {
                val currentRole = navController.currentBackStackEntry?.arguments
                    ?.getString(MainPlaceholderFragment.ARG_ROLE)
                val normalizedCurrent = currentRole ?: MainPlaceholderFragment.ROLE_OWNER
                if (normalizedCurrent == role) return
            }

            R.id.profileFragment,
            R.id.profileEditFragment,
            R.id.changePasswordFragment,
            R.id.deleteAccountFragment,
            R.id.ownerInviteFragment,
            R.id.vesselListFragment,
            R.id.vesselDetailFragment,
            R.id.vesselEditorFragment,
            R.id.tripListFragment,
            R.id.tripDetailFragment,
            R.id.tripEditorFragment,
            R.id.entryListFragment,
            R.id.entryEditorFragment,
            R.id.syncPlaceholderFragment,
            -> return

            else -> Unit
        }
        navigateAsRoot(
            R.id.mainPlaceholderFragment,
            bundleOf(MainPlaceholderFragment.ARG_ROLE to role),
        )
    }

    private fun navigateAsRoot(destinationId: Int, args: Bundle? = null) {
        while (navController.popBackStack()) {
            // Clear all authenticated/auth destinations so back cannot re-enter a stale screen.
        }
        navController.navigate(destinationId, args)
    }

    companion object {
        private val AUTH_DESTINATIONS = setOf(
            R.id.loginFragment,
            R.id.signupOwnerFragment,
            R.id.signupCaptainFragment,
            R.id.sampleFormFragment,
        )
    }
}
