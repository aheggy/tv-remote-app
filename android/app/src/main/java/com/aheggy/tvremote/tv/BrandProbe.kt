package com.aheggy.tvremote.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

// Which kind of TV is at this IP? Used when the person types an IP in the connection fixer,
// because an IP alone doesn't say the brand. Asks each brand's door in turn.
suspend fun detectBrand(ip: String): TvBrand = when {
    fetchSamsungInfo(ip) != null -> TvBrand.SAMSUNG                          // Samsung's info page on 8001
    portOpen(ip, 6466) || portOpen(ip, 6467) -> TvBrand.GOOGLE_TV           // Android TV remote ports
    else -> TvBrand.LG                                                       // LG (3000/3001), tried by its driver
}

// Does something answer on this port within 1.5 seconds?
private suspend fun portOpen(ip: String, port: Int): Boolean = withContext(Dispatchers.IO) {
    if (!isLocalIp(ip)) return@withContext false
    runCatching { Socket().use { it.connect(InetSocketAddress(ip, port), 1_500) }; true }.getOrDefault(false)
}
