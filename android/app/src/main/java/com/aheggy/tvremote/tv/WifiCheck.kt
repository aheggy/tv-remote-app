package com.aheggy.tvremote.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

// The answer to fixer step 1: can this phone reach TVs on the home Wi-Fi?
enum class WifiCheck {
    ON_WIFI,       // good
    VPN_ON,        // a VPN sends traffic away from the home network, so the TV can't be found
    NOT_ON_WIFI,   // mobile data, or no network at all
}

// Decides the answer from what Android tells us about the phone's network.
// A VPN can run on top of Wi-Fi, and it still hides the TV.
fun wifiCheckFrom(hasWifi: Boolean, hasVpn: Boolean): WifiCheck = when {
    hasVpn -> WifiCheck.VPN_ON         // first: a VPN hides the TV even on Wi-Fi
    hasWifi -> WifiCheck.ON_WIFI
    else -> WifiCheck.NOT_ON_WIFI      // mobile data, or no network
}

// A Flow: sends a new WifiCheck every time the phone's network changes (Wi-Fi off, VPN on...).
fun wifiChecks(context: Context): Flow<WifiCheck> = callbackFlow {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)

    // Android calls these whenever the network the phone uses changes.
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            trySend(
                wifiCheckFrom(
                    hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                    hasVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
                )
            )
        }

        override fun onLost(network: Network) {
            trySend(WifiCheck.NOT_ON_WIFI)                 // no network at all
        }
    }

    // Start with "not on Wi-Fi"; if there is a network, Android calls onCapabilitiesChanged right away.
    trySend(WifiCheck.NOT_ON_WIFI)
    connectivity.registerDefaultNetworkCallback(callback)
    awaitClose { connectivity.unregisterNetworkCallback(callback) }   // stop listening when the screen closes
}.distinctUntilChanged()                                              // only send real changes
