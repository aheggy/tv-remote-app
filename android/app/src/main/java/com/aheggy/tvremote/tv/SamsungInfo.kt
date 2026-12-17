package com.aheggy.tvremote.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

// What a Samsung TV says about itself at http://<tv-ip>:8001/api/v2/ (plain web page, no pairing needed).
data class SamsungInfo(
    val id: String,         // stays the same when the IP changes: our unique ID
    val name: String,       // like "Samsung Q60 Series (55)"
    val model: String,      // like "QN55Q60AAFXZA"
    val mac: String,        // Wi-Fi MAC, for Wake-on-LAN
    val isOn: Boolean,      // false = standby (screen off)
)

private val infoClient by lazy {
    OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).build()
}

// Asks the TV. Null if nothing answers there, or it isn't a Samsung TV (a soundbar, a fridge...).
suspend fun fetchSamsungInfo(ip: String): SamsungInfo? {
    if (!isLocalIp(ip)) return null
    return withContext(Dispatchers.IO) {
        try {
            infoClient.newCall(Request.Builder().url("http://$ip:8001/api/v2/").build()).execute().use { r ->
                if (!r.isSuccessful) null else parseSamsungInfo(r.body.string())
            }
        } catch (e: Exception) {
            null
        }
    }
}

fun parseSamsungInfo(json: String): SamsungInfo? {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
    val device = root.optJSONObject("device") ?: return null
    if (!device.optString("type").contains("TV", ignoreCase = true)) return null
    val id = device.optString("id").ifBlank { root.optString("id") }.removePrefix("uuid:").trim()
    if (id.isEmpty()) return null
    return SamsungInfo(
        id = id,
        name = device.optString("name").removePrefix("[TV]").trim(),
        model = device.optString("modelName"),
        mac = device.optString("wifiMac"),
        // Older TVs (2016-2017) don't send PowerState: if they answer, they're on.
        isOn = device.optString("PowerState", "on").equals("on", ignoreCase = true),
    )
}
