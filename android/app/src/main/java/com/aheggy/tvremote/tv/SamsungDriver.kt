package com.aheggy.tvremote.tv

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Base64
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "SamsungDriver"

// The name the TV shows in its "Allow this device?" popup and in its device list.
const val SAMSUNG_APP_NAME = "Steady Remote"

// Saved instead of a token when an older TV (2016-2017) lets us in without one.
private const val NO_TOKEN = "-"

// What the TV says when someone pressed Deny (or the TV still remembers an old Deny).
const val SAMSUNG_DENIED_MESSAGE =
    "The TV said no. If Deny was pressed, the TV now blocks this app. On the TV, go to Settings → General → " +
        "External Device Manager → Device Connection Manager → Device List, delete \"$SAMSUNG_APP_NAME\", then tap Try again " +
        "and press Allow."

// The secure WebSocket address. The app name goes in Base64 (letters and digits only, safe in a web address).
fun samsungRemoteUrl(ip: String, appName: String, token: String?): String {
    val name = Base64.getEncoder().encodeToString(appName.toByteArray(Charsets.UTF_8))
    val base = "wss://$ip:8002/api/v2/channels/samsung.remote.control?name=$name"
    return if (token.isNullOrBlank() || token == NO_TOKEN) base else "$base&token=$token"
}

// Our key names → Samsung's. Kotlin checks that every key is listed (YouTube and Netflix are apps, not keys).
fun samsungKeyFor(key: RemoteKey, playing: Boolean): String? = when (key) {
    RemoteKey.POWER -> "KEY_POWER"
    RemoteKey.VOLUME_UP -> "KEY_VOLUP"
    RemoteKey.VOLUME_DOWN -> "KEY_VOLDOWN"
    RemoteKey.MUTE -> "KEY_MUTE"
    RemoteKey.UP -> "KEY_UP"
    RemoteKey.DOWN -> "KEY_DOWN"
    RemoteKey.LEFT -> "KEY_LEFT"
    RemoteKey.RIGHT -> "KEY_RIGHT"
    RemoteKey.OK -> "KEY_ENTER"
    RemoteKey.BACK -> "KEY_RETURN"
    RemoteKey.HOME -> "KEY_HOME"
    RemoteKey.PLAY_PAUSE -> if (playing) "KEY_PAUSE" else "KEY_PLAY"
    RemoteKey.CHANNEL_UP -> "KEY_CHUP"
    RemoteKey.CHANNEL_DOWN -> "KEY_CHDOWN"
    RemoteKey.SETTINGS -> "KEY_MENU"
    RemoteKey.INPUT -> "KEY_SOURCE"
    RemoteKey.RED -> "KEY_RED"
    RemoteKey.GREEN -> "KEY_GREEN"
    RemoteKey.YELLOW -> "KEY_YELLOW"
    RemoteKey.BLUE -> "KEY_CYAN"           // Samsung calls its blue button "cyan"
    RemoteKey.REWIND -> "KEY_REWIND"
    RemoteKey.STOP -> "KEY_STOP"
    RemoteKey.FAST_FORWARD -> "KEY_FF"
    RemoteKey.YOUTUBE, RemoteKey.NETFLIX -> null
}

// One app we can open, and the Samsung app IDs to try (newest first).
private data class SamsungApp(val name: String, val ids: List<String>)

private val YOUTUBE_APP = SamsungApp("YouTube", listOf("111299001912"))
private val NETFLIX_APP = SamsungApp("Netflix", listOf("3201907018807", "11101200001"))

// Talks to Samsung Tizen TVs (2016 and newer) over one secure WebSocket on port 8002.
// The first time, the TV shows "Allow / Deny"; on Allow it sends a token we save, so it never asks again.
// See docs/learning/samsung-pairing.md.
class SamsungDriver : TvDriver {
    @Volatile private var socket: WebSocket? = null
    @Volatile private var dropListener: (() -> Unit)? = null

    // The first answer after opening: "ms.channel.connect" (we're in) or "ms.channel.unauthorized" (Deny).
    @Volatile private var welcome: CompletableDeferred<JSONObject>? = null
    @Volatile private var connected = false          // true once the TV let us in
    @Volatile private var textBoxOpen = false        // the TV's on-screen keyboard is showing
    @Volatile private var installedApps: JSONArray? = null

    // Samsung has play and pause keys, but no single toggle, so we remember which we sent last.
    // We guess "playing" at first, so the first press pauses (what people usually want).
    private var playing = true

    override fun setDropListener(listener: (() -> Unit)?) {
        dropListener = listener
    }

    override suspend fun connect(tv: SavedTv): SavedTv {
        disconnect()
        val ip = tv.ipAddress
        require(isLocalIp(ip)) { "Not a home-network address: $ip" }

        // The info page: name, MAC (for turning it on later) and whether it's on.
        val info = fetchSamsungInfo(ip)
        if (info != null && !info.isOn) throw TvOffException("The TV is off.")

        val token = tv.pairingKey
        val firstTime = token == null
        val answer = CompletableDeferred<JSONObject>()
        welcome = answer
        val client = localTvHttpClient(ip)
        socket = openSocket(client, samsungRemoteUrl(ip, SAMSUNG_APP_NAME, token))

        // A TV that knows us answers at once. The first time, give the person time to press Allow.
        val hello = try {
            withTimeoutOrNull(if (firstTime) 45_000 else 10_000) { answer.await() }
        } catch (e: IOException) {
            null                                        // the TV closed the connection while we waited
        } ?: run {
            closeSocket()
            throw if (firstTime) TvRefusedException("Nobody pressed Allow on the TV in time. Tap Try again, then press Allow on the TV.")
            else IOException("The TV didn't answer")
        }

        if (hello.optString("event") == "ms.channel.unauthorized") {
            closeSocket()
            throw TvRefusedException(SAMSUNG_DENIED_MESSAGE)
        }
        val newToken = hello.optJSONObject("data")?.optString("token").orEmpty()
        Log.d(TAG, "Connected" + if (newToken.isNotEmpty()) " (new token)" else "")
        connected = true

        askInstalledApps()
        return tv.copy(
            pairingKey = newToken.ifEmpty { token ?: NO_TOKEN },
            name = tv.name.ifBlank { info?.name.orEmpty() },
            uniqueId = tv.uniqueId.ifBlank { info?.id.orEmpty() },
            macAddress = info?.mac?.takeIf { it.isNotBlank() } ?: tv.macAddress,
        )
    }

    override suspend fun sendKey(key: RemoteKey) {
        when (key) {
            RemoteKey.YOUTUBE -> openApp(YOUTUBE_APP)
            RemoteKey.NETFLIX -> openApp(NETFLIX_APP)
            else -> {
                val name = samsungKeyFor(key, playing) ?: return   // playing → pause, paused → play
                if (key == RemoteKey.PLAY_PAUSE) playing = !playing
                if (key == RemoteKey.STOP) playing = false      // so the next Play/Pause press plays
                send(
                    JSONObject().put("method", "ms.remote.control").put(
                        "params", JSONObject()
                            .put("Cmd", "Click")
                            .put("DataOfCmd", name)
                            .put("Option", "false")
                            .put("TypeOfRemote", "SendRemoteKey")
                    )
                )
            }
        }
    }

    override suspend fun sendText(text: String) {
        // The TV only takes text while its on-screen keyboard is open (a search box, a login...).
        if (!textBoxOpen) throw TypingNotSupportedException("Open a search or text box on the TV first, then type.")
        val encoded = Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
        send(
            JSONObject().put("method", "ms.remote.control").put(
                "params", JSONObject()
                    .put("Cmd", encoded)
                    .put("DataOfCmd", "base64")
                    .put("TypeOfRemote", "SendInputString")
            )
        )
        send(JSONObject().put("method", "ms.remote.control").put("params", JSONObject().put("TypeOfRemote", "SendInputEnd")))
    }

    override fun disconnect() = closeSocket()

    // --- Apps ------------------------------------------------------------------------

    // Asks the TV for its installed apps, so we open YouTube and Netflix with the right ID and type.
    private fun askInstalledApps() {
        socket?.send(
            JSONObject().put("method", "ms.channel.emit")
                .put("params", JSONObject().put("event", "ed.installedApp.get").put("to", "host"))
                .toString()
        )
    }

    // Opens an app with the TV's app command. Uses the TV's own list if it sent one, else the known IDs.
    private fun openApp(app: SamsungApp) {
        val listed = installedApps?.let { list ->
            (0 until list.length()).map { list.getJSONObject(it) }
                .firstOrNull { it.optString("name").equals(app.name, ignoreCase = true) || it.optString("appId") in app.ids }
        }
        val launches = if (listed != null) {
            // app_type 2 means a "deep link" app; the others start the normal way.
            listOf(listed.optString("appId") to if (listed.optInt("app_type") == 2) "DEEP_LINK" else "NATIVE_LAUNCH")
        } else {
            app.ids.map { it to "DEEP_LINK" }           // try each known ID; the TV ignores ones it doesn't have
        }
        for ((id, type) in launches) {
            send(
                JSONObject().put("method", "ms.channel.emit").put(
                    "params", JSONObject()
                        .put("event", "ed.apps.launch")
                        .put("to", "host")
                        .put("data", JSONObject().put("appId", id).put("action_type", type))
                )
            )
        }
    }

    // --- Messages ----------------------------------------------------------------------

    private fun send(message: JSONObject) {
        val s = socket ?: throw IOException("Not connected")
        if (!s.send(message.toString())) throw IOException("Connection lost")
    }

    // Runs on OkHttp's thread for every message from the TV.
    private fun onMessage(text: String) {
        val message = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (val event = message.optString("event")) {
            "ms.channel.connect", "ms.channel.unauthorized" -> welcome?.complete(message)
            "ms.remote.imeStart" -> textBoxOpen = true
            "ms.remote.imeEnd" -> textBoxOpen = false
            "ed.installedApp.get" -> installedApps = message.optJSONObject("data")?.optJSONArray("data")
            "ms.error" -> Log.w(TAG, "TV error: ${message.optJSONObject("data")?.optString("message")}")
            else -> if (event.isNotEmpty()) Log.d(TAG, "Event $event")
        }
    }

    // --- Socket ------------------------------------------------------------------------

    // Opens the WebSocket, or throws after 5 seconds.
    private suspend fun openSocket(client: OkHttpClient, url: String): WebSocket =
        withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { cont ->
                val s = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (cont.isActive) cont.resume(webSocket)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) = this@SamsungDriver.onMessage(text)

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (cont.isActive) cont.resumeWithException(t) else onDropped(webSocket)
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                        onDropped(webSocket)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onDropped(webSocket)
                })
                cont.invokeOnCancellation { s.cancel() }
            }
        } ?: throw IOException("Timed out opening the TV connection")

    // The TV went away (turned off, Wi-Fi dropped), or closed the connection while we waited for Allow.
    // Sockets we closed ourselves are already null here, so disconnect() never reports a drop.
    private fun onDropped(s: WebSocket) {
        if (s !== socket) return
        val wasConnected = connected
        closeSocket()
        welcome?.completeExceptionally(IOException("The TV closed the connection"))  // does nothing if it already answered
        if (wasConnected) {
            Log.d(TAG, "Dropped")
            dropListener?.invoke()
        }
    }

    private fun closeSocket() {
        val s = socket
        socket = null
        connected = false
        s?.close(1000, null)
    }
}
