package com.veyra.app.presentation.bank

import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest

private fun ConnectivityManager.networkChanges() =
    callbackFlow<Network?> {
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(network)
                }

                override fun onLost(network: Network) {
                    trySend(null)
                }
            }
        registerDefaultNetworkCallback(callback)
        awaitClose { unregisterNetworkCallback(callback) }
    }

/** Reconnects only trigger reads while an authenticated UI is visible. */
@Composable
internal fun WalletSync(onReconnect: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val sync by rememberUpdatedState(onReconnect)
    LaunchedEffect(owner, context) {
        val manager =
            context.getSystemService(ConnectivityManager::class.java) ?: return@LaunchedEffect
        var previous = manager.activeNetwork
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (manager.activeNetwork == null) previous = null
            manager.networkChanges().collectLatest { network ->
                if (network != null && previous != network) {
                    delay(500)
                    sync()
                }
                previous = network
            }
        }
    }
}
