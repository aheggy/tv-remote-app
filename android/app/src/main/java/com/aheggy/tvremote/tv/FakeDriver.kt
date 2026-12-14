package com.aheggy.tvremote.tv

import android.util.Log

private const val TAG = "Remote"

// A pretend driver with no TV behind it. It only logs,
// so we can test the screen without a TV.
class FakeDriver : TvDriver {
    override suspend fun connect(tv: SavedTv): SavedTv {
        Log.d(TAG, "FakeDriver: connect to ${tv.name}")
        return tv
    }

    override suspend fun sendKey(key: RemoteKey) {
        Log.d(TAG, "FakeDriver: send $key")
    }

    override suspend fun sendText(text: String) {
        Log.d(TAG, "FakeDriver: type \"$text\"")
    }
}
