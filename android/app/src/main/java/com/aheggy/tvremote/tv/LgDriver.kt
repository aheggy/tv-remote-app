package com.aheggy.tvremote.tv

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "LgDriver"

// What one of our keys becomes on an LG TV.
private sealed interface LgCommand {
    // A command on the main socket, like "ssap://audio/volumeUp".
    data class Ssap(val uri: String) : LgCommand
    // A button on the "pointer input" socket, like "UP" or "ENTER".
    data class Button(val name: String) : LgCommand
    // Open an app on the TV by its webOS app id, like "netflix".
    data class Launch(val appId: String) : LgCommand
}

// Talks to LG webOS TVs.
// Two WebSockets: the main one for ssap:// commands (volume, power, media),
// and a "pointer" one for arrows, OK, back, home and mute.
class LgDriver : TvDriver {
    @Volatile private var main: WebSocket? = null
    @Volatile private var pointer: WebSocket? = null

    // Requests waiting for the TV's answer, by message id.
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
    private val nextId = AtomicInteger(1)

    // Set when the TV shows its "accept this app?" prompt.
    @Volatile private var promptShown = false

    // Told when the connection drops by itself (see TvDriver.setDropListener).
    @Volatile private var dropListener: (() -> Unit)? = null

    override fun setDropListener(listener: (() -> Unit)?) {
        dropListener = listener
    }

    // LG has play and pause, but no single toggle, so we remember which one we sent last.
    // We can't know at the start, so we guess "playing": the first press then sends pause, which is what
    // people want most often (stop the video that's on). If it was already paused, a second press plays.
    private var playing = true

    override suspend fun connect(tv: SavedTv): SavedTv {
        disconnect()
        val ip = tv.ipAddress
        require(isLocalIp(ip)) { "Not a home-network address: $ip" }
        val client = makeClient(ip)

        // Older LG TVs use plain ws:// on port 3000, newer ones secure wss:// on 3001.
        var lastError: Exception? = null
        for (url in listOf("ws://$ip:3000", "wss://$ip:3001")) {
            try {
                Log.d(TAG, "Trying $url")
                main = openSocket(client, url) { text -> onMainMessage(text) }
                val key = register(tv.pairingKey)
                pointer = openPointerSocket(client, ip)
                Log.d(TAG, "Connected on $url")
                // Ask the TV for its model (like "LG 55UQ7570PUJ") until we know it, unless the user renamed it.
                // "LG TV" was the old stand-in name, so it counts as not known. Empty = still not known.
                val name = if (tv.name.isBlank() || tv.name == "LG TV") askModelName()?.let { "LG $it" } ?: "" else tv.name
                return tv.copy(pairingKey = key, name = name)
            } catch (e: CancellationException) {
                closeSockets()
                throw e
            } catch (e: TvRefusedException) {
                closeSockets()
                throw e // the TV said no: another port won't help
            } catch (e: Exception) {
                Log.d(TAG, "$url failed: ${e.message}")
                lastError = e
                closeSockets()
            }
        }
        throw IOException("Couldn't reach the TV at $ip", lastError)
    }

    override suspend fun sendKey(key: RemoteKey) {
        when (val command = commandFor(key)) {
            is LgCommand.Ssap -> request(command.uri)
            is LgCommand.Launch -> request("ssap://system.launcher/launch", JSONObject().put("id", command.appId))
            is LgCommand.Button -> {
                val socket = pointer ?: throw IOException("Not connected")
                // The pointer socket uses plain text lines, not JSON. An empty line ends a message.
                if (!socket.send("type:button\nname:${command.name}\n\n")) {
                    throw IOException("Connection lost")
                }
            }
        }
    }

    override suspend fun sendText(text: String) {
        // Types into the text box that is open on the TV (search, login...).
        request("ssap://com.webos.service.ime/insertText", JSONObject().put("text", text).put("replace", false))
    }

    override fun disconnect() = closeSockets()

    // Our key names → LG's. Kotlin checks that every RemoteKey is listed here.
    private fun commandFor(key: RemoteKey): LgCommand = when (key) {
        RemoteKey.POWER -> LgCommand.Ssap("ssap://system/turnOff") // turning on needs Wake-on-LAN (Phase 4)
        RemoteKey.VOLUME_UP -> LgCommand.Ssap("ssap://audio/volumeUp")
        RemoteKey.VOLUME_DOWN -> LgCommand.Ssap("ssap://audio/volumeDown")
        RemoteKey.MUTE -> LgCommand.Button("MUTE")
        RemoteKey.UP -> LgCommand.Button("UP")
        RemoteKey.DOWN -> LgCommand.Button("DOWN")
        RemoteKey.LEFT -> LgCommand.Button("LEFT")
        RemoteKey.RIGHT -> LgCommand.Button("RIGHT")
        RemoteKey.OK -> LgCommand.Button("ENTER")
        RemoteKey.BACK -> LgCommand.Button("BACK")
        RemoteKey.HOME -> LgCommand.Button("HOME")
        RemoteKey.PLAY_PAUSE -> {
            playing = !playing
            LgCommand.Ssap(if (playing) "ssap://media.controls/play" else "ssap://media.controls/pause")
        }
        RemoteKey.CHANNEL_UP -> LgCommand.Button("CHANNELUP")
        RemoteKey.CHANNEL_DOWN -> LgCommand.Button("CHANNELDOWN")
        RemoteKey.SETTINGS -> LgCommand.Button("MENU")
        RemoteKey.INPUT -> LgCommand.Launch("com.webos.app.inputpicker")
        RemoteKey.RED -> LgCommand.Button("RED")
        RemoteKey.GREEN -> LgCommand.Button("GREEN")
        RemoteKey.YELLOW -> LgCommand.Button("YELLOW")
        RemoteKey.BLUE -> LgCommand.Button("BLUE")
        RemoteKey.REWIND -> LgCommand.Ssap("ssap://media.controls/rewind")
        RemoteKey.STOP -> {
            playing = false                        // so the next Play/Pause press plays
            LgCommand.Ssap("ssap://media.controls/stop")
        }
        RemoteKey.FAST_FORWARD -> LgCommand.Ssap("ssap://media.controls/fastForward")
        RemoteKey.YOUTUBE -> LgCommand.Launch("youtube.leanback.v4")
        RemoteKey.NETFLIX -> LgCommand.Launch("netflix")
    }

    // --- Pairing ---------------------------------------------------------------

    // Says hello to the TV. With a saved key the TV accepts silently;
    // without one it shows a prompt and we wait up to a minute for the user.
    // Returns the client key to save.
    private suspend fun register(savedKey: String?): String {
        var answer = registerWith(JSONObject(LG_MANIFEST_JSON), savedKey)

        // Since a 2026 firmware update, LG TVs block the signed manifest (see LESSONS.md),
        // even with a saved key. They still accept the same manifest without its signature.
        if (answer.optString("error").contains("blacklisted certificate", ignoreCase = true)) {
            Log.d(TAG, "TV blocks the signed manifest, trying unsigned")
            answer = registerWith(unsignedManifest(), savedKey)
        }

        if (answer.optString("type") != "registered") {
            // Usually the user pressed Deny / No on the TV.
            throw TvRefusedException("The TV said no: ${answer.optString("error", "pairing refused")}")
        }
        return answer.getJSONObject("payload").getString("client-key")
    }

    // Sends one "register" message with this manifest and returns the TV's final answer.
    private suspend fun registerWith(manifest: JSONObject, savedKey: String?): JSONObject {
        promptShown = false
        val payload = JSONObject()
            .put("forcePairing", false)
            .put("pairingType", "PROMPT")
            .put("manifest", manifest)
        if (savedKey != null) payload.put("client-key", savedKey)

        val id = "register_${nextId.getAndIncrement()}"
        val message = JSONObject().put("type", "register").put("id", id).put("payload", payload)
        // A TV that knows us answers in a moment. If it shows the prompt instead, give the user a minute.
        return exchange(id, message, timeoutMs = 10_000, extraWaitMs = { if (promptShown) 50_000 else 0 })
            ?: throw if (promptShown) TvRefusedException("Nobody pressed Accept on the TV in time.")
                     else IOException("The TV didn't answer")
    }

    // The LG manifest without its "signed" and "signatures" parts.
    private fun unsignedManifest(): JSONObject {
        val manifest = JSONObject(LG_MANIFEST_JSON) // a fresh copy we can change
        manifest.remove("signed")       // the part LG signed with its old test certificate
        manifest.remove("signatures")   // the signature the TV now blocks
        return manifest
    }

    // Asks the main socket where the pointer socket is, then opens it.
    private suspend fun openPointerSocket(client: OkHttpClient, ip: String): WebSocket {
        val answer = request("ssap://com.webos.service.networkinput/getPointerInputSocket")
        val path = answer.getJSONObject("payload").getString("socketPath")
        // Only follow it if it points back to the same TV.
        if (!path.contains("://$ip:")) throw IOException("Unexpected pointer socket address")
        return openSocket(client, path) { /* the pointer socket sends nothing we need */ }
    }

    // The TV's model, like "OLED55C3", to name it in the app. Not needed, so failures are ignored.
    private suspend fun askModelName(): String? = try {
        request("ssap://system/getSystemInfo").optJSONObject("payload")
            ?.optString("modelName")?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
    }

    // --- Messages on the main socket --------------------------------------------

    // Sends one ssap:// request and waits up to 5 seconds for the answer.
    private suspend fun request(uri: String, payload: JSONObject = JSONObject()): JSONObject {
        val id = "req_${nextId.getAndIncrement()}"
        val message = JSONObject().put("type", "request").put("id", id).put("uri", uri).put("payload", payload)
        val answer = exchange(id, message, timeoutMs = 5_000) ?: throw IOException("The TV didn't answer")
        if (answer.optString("type") == "error") {
            // The TV understood but said no (for example no permission). Log it, don't drop the connection.
            Log.w(TAG, "$uri -> ${answer.optString("error")}")
        }
        return answer
    }

    // Sends a message and waits for the answer with the same id. Null if it took too long.
    // extraWaitMs: asked after the first wait; more time to wait (used while the TV shows its prompt).
    private suspend fun exchange(
        id: String,
        message: JSONObject,
        timeoutMs: Long,
        extraWaitMs: () -> Long = { 0 },
    ): JSONObject? {
        val socket = main ?: throw IOException("Not connected")
        val answer = CompletableDeferred<JSONObject>()
        waiting[id] = answer
        try {
            if (!socket.send(message.toString())) throw IOException("Connection lost")
            return withTimeoutOrNull(timeoutMs) { answer.await() }
                ?: withTimeoutOrNull(extraWaitMs()) { answer.await() }
        } finally {
            waiting.remove(id)
        }
    }

    // Runs on OkHttp's thread for every message from the TV.
    private fun onMainMessage(text: String) {
        val message = try { JSONObject(text) } catch (e: Exception) { return }
        val id = message.optString("id")
        val payload = message.optJSONObject("payload")
        if (message.optString("type") == "response" && payload?.optString("pairingType") == "PROMPT") {
            // Not the final answer: the TV is showing its prompt. Keep waiting.
            promptShown = true
            Log.d(TAG, "TV is showing the accept prompt")
            return
        }
        waiting[id]?.complete(message)
    }

    // --- Sockets ------------------------------------------------------------------

    // Opens a WebSocket, or throws after 5 seconds.
    private suspend fun openSocket(client: OkHttpClient, url: String, onText: (String) -> Unit): WebSocket =
        withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { cont ->
                val socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (cont.isActive) cont.resume(webSocket)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) = onText(text)

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (cont.isActive) cont.resumeWithException(t) else onDropped(webSocket)
                    }

                    // The TV is closing the connection: agree to close, and treat it as a drop.
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                        onDropped(webSocket)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onDropped(webSocket)
                })
                cont.invokeOnCancellation { socket.cancel() }
            }
        } ?: throw IOException("Timed out opening $url")

    // The TV went away (turned off, Wi-Fi dropped). Close both sockets and tell the app once.
    // Sockets we closed ourselves are already null here, so disconnect() never reports a drop.
    private fun onDropped(socket: WebSocket) {
        if (socket !== main && socket !== pointer) return
        Log.d(TAG, if (socket === main) "Main socket dropped" else "Pointer socket dropped")
        closeSockets()
        dropListener?.invoke()
    }

    private fun closeSockets() {
        main?.close(1000, null)
        pointer?.close(1000, null)
        main = null
        pointer = null
        failWaiting()
    }

    private fun failWaiting() {
        waiting.values.forEach { it.completeExceptionally(IOException("Connection lost")) }
        waiting.clear()
    }

    // An HTTP client for this one TV. Newer LG TVs use a self-signed certificate on port 3001,
    // which normal checks would reject. We accept it, but ONLY when talking to this TV's
    // home-network IP (see hostnameVerifier); this client is never used for anything else.
    private fun makeClient(ip: String): OkHttpClient {
        val acceptTvCertificate = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ssl = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(acceptTvCertificate), SecureRandom())
        }
        return OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, acceptTvCertificate)
            .hostnameVerifier { host, _ -> host == ip && isLocalIp(host) }
            .connectTimeout(4, TimeUnit.SECONDS)
            // A small "are you there?" every 15 s. If the TV stops answering (unplugged, Wi-Fi gone),
            // the socket fails and onDropped runs, instead of waiting for the next key press.
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }
}
