package com.lebgaa.catchlog.ui.navigation

import android.os.Bundle
import androidx.annotation.IdRes
import androidx.navigation.NavController
import androidx.navigation.navOptions

/**
 * Direct navigation with launchSingleTop prevents duplicate back-stack loops from repeated taps.
 */
fun NavController.navigateSingleTop(
    @IdRes destinationId: Int,
    args: Bundle? = null,
) {
    if (currentDestination?.id == destinationId) return
    navigate(
        destinationId,
        args,
        navOptions {
            launchSingleTop = true
        },
    )
}
