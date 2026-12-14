package com.aheggy.tvremote.tv

// The shape every brand's driver must have. The screen only knows this shape,
// so adding a brand never touches the screen.
interface TvDriver {
    // Pair the first time, or reconnect with the saved pairing key.
    // Returns the TV with anything new filled in (like the pairing key), so it can be saved.
    suspend fun connect(tv: SavedTv): SavedTv

    // Send one button press. Throws if the connection is gone.
    suspend fun sendKey(key: RemoteKey)

    // Type text on the TV. Does nothing unless a driver supports it.
    suspend fun sendText(text: String) {}

    // Close the connection (when switching TVs or closing the app).
    fun disconnect() {}
}

// The TV said no (for example the user pressed "Deny" on the TV).
// Different from a network problem: trying again on another port won't help.
class TvRefusedException(message: String) : Exception(message)
