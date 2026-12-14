package com.aheggy.tvremote.tv

// The shape every brand's driver must have. The screen only knows this shape,
// so adding a brand never touches the screen.
interface TvDriver {
    // Pair the first time, or reconnect with the saved pairing key.
    suspend fun connect(tv: SavedTv)

    // Send one button press.
    suspend fun sendKey(key: RemoteKey)

    // Type text on the TV. Does nothing unless a driver supports it.
    suspend fun sendText(text: String) {}
}
