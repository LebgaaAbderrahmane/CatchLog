package com.lebgaa.catchlog.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Connectivity hint used only by sync scheduling/UI; real network failures remain normal results. */
interface ConnectivityMonitor {
    fun isOnline(): Boolean
    fun observeOnline(): Flow<Boolean>
}

class AndroidConnectivityMonitor(context: Context) : ConnectivityMonitor {
    private val appContext = context.applicationContext

    private fun manager(): ConnectivityManager? =
        appContext.getSystemService(ConnectivityManager::class.java)

    override fun isOnline(): Boolean {
        val connectivityManager = manager() ?: return false
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun observeOnline(): Flow<Boolean> = callbackFlow {
        val connectivityManager = manager()
        if (connectivityManager == null) {
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isOnline())
            }

            override fun onLost(network: Network) {
                trySend(isOnline())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                trySend(isOnline())
            }
        }
        trySend(isOnline())
        try {
            connectivityManager.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            trySend(isOnline())
        }
        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()
}

/** Deterministic monitor for fakes/tests; can toggle offline explicitly. */
class MutableConnectivityMonitor(initialOnline: Boolean = true) : ConnectivityMonitor {
    val online = MutableStateFlow(initialOnline)

    override fun isOnline(): Boolean = online.value
    override fun observeOnline(): Flow<Boolean> = online
}
