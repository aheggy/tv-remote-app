package com.aheggy.tvremote.tv

// Our own key names. Each brand's driver turns these into that brand's names
// (for example OK becomes Samsung "KEY_ENTER").
enum class RemoteKey {
    POWER,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    OK,
    BACK,
    HOME,
    PLAY_PAUSE,
    // Added with the new remote (Phase 5):
    CHANNEL_UP,
    CHANNEL_DOWN,
    SETTINGS,
    INPUT,          // pick HDMI 1, HDMI 2, TV...
    RED,            // the four color buttons, A B C D on our screen
    GREEN,
    YELLOW,
    BLUE,
    REWIND,
    STOP,
    FAST_FORWARD,
    YOUTUBE,        // open the app on the TV
    NETFLIX,
}
