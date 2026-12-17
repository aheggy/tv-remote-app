package com.aheggy.tvremote.tv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.util.Collections
import kotlin.coroutines.resume

private const val TAG = "MdnsScanner"

// Google TV / Android TV devices announce themselves with this mDNS "service type".
const val ANDROID_TV_SERVICE = "_androidtvremote2._tcp"

// mDNS (also called Bonjour): devices on the Wi-Fi announce "I'm here, I offer this service".
// Android's NsdManager listens for those announcements for us. We find Google TV devices this way.
class MdnsScanner(context: Context) {
    private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)

    suspend fun scan(timeoutMs: Long = 3000): List<FoundTv> {
        val services = discover(timeoutMs)
        // Each announcement has only a name. "Resolving" asks for its IP and details, one at a time.
        val found = services.mapNotNull { resolve(it)?.let(::toFoundTv) }
        Log.d(TAG, "Scan done: found ${found.size} Google TV(s)")
        return found.distinctBy { it.uniqueId }
    }

    // Listens for announcements for timeoutMs milliseconds.
    private suspend fun discover(timeoutMs: Long): List<NsdServiceInfo> {
        val services = Collections.synchronizedList(mutableListOf<NsdServiceInfo>())
        val started = CompletableDeferred<Boolean>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) { started.complete(true) }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { started.complete(false) }
            override fun onServiceFound(info: NsdServiceInfo) { services.add(info) }
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        nsd.discoverServices(ANDROID_TV_SERVICE, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            if (withTimeoutOrNull(2_000) { started.await() } != true) return emptyList()
            delay(timeoutMs)
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }   // throws if it never started; that's fine
        }
        return services.toList().distinctBy { it.serviceName }
    }

    // Asks for one service's IP and details. Null if it doesn't answer within 3 seconds.
    @Suppress("DEPRECATION") // resolveService still works on new Android; its replacement needs Android 14
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? = withTimeoutOrNull(3_000) {
        suspendCancellableCoroutine { cont ->
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    if (cont.isActive) cont.resume(info)
                }
            })
        }
    }

    @Suppress("DEPRECATION")
    private fun toFoundTv(info: NsdServiceInfo): FoundTv? {
        val ip = if (Build.VERSION.SDK_INT >= 34) {
            info.hostAddresses.filterIsInstance<Inet4Address>().firstOrNull()?.hostAddress
        } else {
            info.host?.hostAddress
        } ?: return null
        val bt = info.attributes["bt"]?.toString(Charsets.UTF_8)   // the TV's Bluetooth address, in the "TXT" details
        return androidTvFromMdns(info.serviceName, ip, bt)
    }
}

// The unique ID: the "bt" (Bluetooth address) detail if the TV sends it, else its mDNS name.
// Both stay the same when the router gives the TV a new IP. Only home-network IPs.
fun androidTvFromMdns(serviceName: String, ip: String, bt: String?): FoundTv? {
    if (!isLocalIp(ip)) return null
    val id = bt?.trim()?.takeIf { it.isNotEmpty() } ?: serviceName.trim()
    if (id.isEmpty()) return null
    return FoundTv(ipAddress = ip, uniqueId = id, brand = TvBrand.GOOGLE_TV, name = serviceName.trim())
}
