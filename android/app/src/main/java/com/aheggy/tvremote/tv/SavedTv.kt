package com.aheggy.tvremote.tv

// Which kind of TV this is, so we know which driver to use.
enum class TvBrand { SAMSUNG, LG, GOOGLE_TV }


// Everything we remember about one TV, saved on the phone only.
data class SavedTv(
    val name: String,          // what the user calls it, like "Living room"
    val ipAddress: String,
    val uniqueId: String,
    val pairingKey: String?,
    val lastUsedAt: Long,
    val brand: TvBrand,

) {
    // When printed (for example in a log), hide the pairing key: it's a secret.
    override fun toString() =
        "SavedTv(name=$name, brand=$brand, ip=$ipAddress, uniqueId=$uniqueId, paired=${pairingKey != null})"
}
