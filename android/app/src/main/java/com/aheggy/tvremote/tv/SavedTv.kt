package com.aheggy.tvremote.tv

// Which kind of TV this is, so we know which driver to use.
// GOOGLE_TV covers every TV or box that runs Google TV / Android TV (Sony, TCL, Philips, Hisense, Chromecast...).
enum class TvBrand { SAMSUNG, LG, GOOGLE_TV }


// Everything we remember about one TV, saved on the phone only.
data class SavedTv(
    val name: String,          // what the user calls it, like "Living room"
    val ipAddress: String,
    val uniqueId: String,
    val pairingKey: String?,
    val lastUsedAt: Long,
    val brand: TvBrand,
    // The TV's Wi-Fi MAC address, like "aa:bb:cc:dd:ee:ff". Needed to wake a Samsung that is off
    // (Wake-on-LAN). Empty if we don't know it.
    val macAddress: String = "",
) {
    // When printed (for example in a log), hide the pairing key: it's a secret.
    override fun toString() =
        "SavedTv(name=$name, brand=$brand, ip=$ipAddress, uniqueId=$uniqueId, paired=${pairingKey != null})"
}

// Same TV = same unique ID. A TV saved before discovery has no ID yet, so then: same brand and IP.
fun SavedTv.isSameTvAs(other: SavedTv): Boolean =
    if (uniqueId.isNotBlank() && other.uniqueId.isNotBlank()) uniqueId == other.uniqueId
    else brand == other.brand && ipAddress == other.ipAddress

// Is this TV from the scan one we already saved? Same rule as isSameTvAs.
fun FoundTv.isSaved(saved: List<SavedTv>): Boolean = saved.any {
    if (uniqueId.isNotBlank() && it.uniqueId.isNotBlank()) uniqueId == it.uniqueId
    else brand == it.brand && ipAddress == it.ipAddress
}
