package com.aheggy.tvremote.tv

// The shape every brand's driver must have. The screen only knows this shape,
// so adding a brand never touches the screen. (One driver per brand: LgDriver, SamsungDriver, AndroidTvDriver.)
interface TvDriver {
    // Pair the first time, or reconnect with the saved pairing key.
    // Returns the TV with anything new filled in (like the pairing key), so it can be saved.
    suspend fun connect(tv: SavedTv): SavedTv

    // Send one button press. Throws if the connection is gone.
    // Power, YouTube and Netflix are keys too: each driver turns them into its brand's own command
    // (a key code, an "open this app" message...).
    suspend fun sendKey(key: RemoteKey)

    // Type text into the text box open on the TV. Throws TypingNotSupportedException if this TV can't.
    suspend fun sendText(text: String) {
        throw TypingNotSupportedException("This TV can't take typing from the phone.")
    }

    // Close the connection (when switching TVs or closing the app).
    fun disconnect() {}

    // The driver calls `listener` once if the connection drops by itself (TV off, Wi-Fi gone),
    // so the app can reconnect without waiting for a key press. Not called after disconnect().
    fun setDropListener(listener: (() -> Unit)?) {}
}

// The TV said no (for example the user pressed "Deny" on the TV, or cancelled pairing).
// Different from a network problem: trying again on another port won't help.
class TvRefusedException(message: String) : Exception(message)

// The TV answered, but it is asleep (standby). Turning it on is the fix, not retrying.
class TvOffException(message: String) : Exception(message)

// The TV can't take text right now (no text box open on it, or the brand doesn't support it).
class TypingNotSupportedException(message: String) : Exception(message)

// How a driver asks the person for the code the TV shows while pairing (Google TV).
// `wrongBefore` = the last code was wrong, so the dialog says "Code was wrong, try again".
// Returns the typed code, or null if the person cancelled.
fun interface PairingCodeAsker {
    suspend fun ask(wrongBefore: Boolean): String?
}
