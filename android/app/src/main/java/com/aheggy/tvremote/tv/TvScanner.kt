package com.aheggy.tvremote.tv

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

// Looks for every kind of TV at once: SSDP (LG, Samsung) and mDNS (Google TV), side by side.
class TvScanner(context: Context) {
    private val ssdp = SsdpScanner(context)
    private val mdns = MdnsScanner(context)

    suspend fun scan(): List<FoundTv> = coroutineScope {
        val bySsdp = async { safely("SSDP") { ssdp.scan() } }
        val byMdns = async { safely("mDNS") { mdns.scan() } }
        (bySsdp.await() + byMdns.await()).distinctBy { it.brand to it.uniqueId }
    }

    // One search failing (for example multicast blocked) must not hide what the other one found.
    private suspend fun safely(what: String, scan: suspend () -> List<FoundTv>): List<FoundTv> = try {
        scan()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d("TvScanner", "$what search failed: ${e.message}")
        emptyList()
    }
}
