package com.aheggy.tvremote.tv.androidtv

import android.util.Log
import com.aheggy.tvremote.tv.PairingCodeAsker
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.TvDriver
import com.aheggy.tvremote.tv.TvRefusedException
import com.aheggy.tvremote.tv.TypingNotSupportedException
import com.aheggy.tvremote.tv.isLocalIp
import com.aheggy.tvremote.tv.tvSslContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket

private const val TAG = "AndroidTvDriver"

private const val PAIRING_PORT = 6467   // pairing: once, with the code from the TV screen
private const val REMOTE_PORT = 6466    // remote control: every time
private const val CLIENT_NAME = "Steady Remote"
private const val MAX_CODE_TRIES = 3

// What we save as "pairing key". The real key is our certificate in the Android Keystore (AndroidTvCertificate);
// this only says "this TV accepted it".
const val ANDROID_TV_PAIRED = "certificate"

// The TV let the TLS connection fail, or closed it before saying hello: it doesn't know our certificate.
private class NotPairedException(cause: Throwable?) : IOException("The TV doesn't know this phone yet", cause)

// The TV said the code was wrong.
private class WrongCodeException : IOException("Wrong code")

// Talks to Google TV and Android TV (Sony, TCL, Philips, Hisense, Chromecast with Google TV...),
// with the Android TV Remote protocol v2: TLS sockets carrying small protobuf messages.
// See docs/learning/android-tv-pairing.md for how pairing works.
class AndroidTvDriver(private val askCode: PairingCodeAsker) : TvDriver {
    @Volatile private var socket: SSLSocket? = null
    @Volatile private var dropListener: (() -> Unit)? = null
    private val writeLock = Any()

    // Filled in from the TV's messages.
    @Volatile private var features = 0              // what both sides support (RemoteMsg.FEATURE_...)
    @Volatile private var deviceName: String? = null
    @Volatile private var imeCounter = 0            // needed to type text into the TV's text box
    @Volatile private var fieldCounter = 0
    @Volatile private var textBoxSeen = false       // the TV has shown its keyboard at least once

    override fun setDropListener(listener: (() -> Unit)?) {
        dropListener = listener
    }

    override suspend fun connect(tv: SavedTv): SavedTv {
        disconnect()
        val ip = tv.ipAddress
        require(isLocalIp(ip)) { "Not a home-network address: $ip" }

        if (tv.pairingKey == null) pair(ip)            // first time: the TV shows a code
        try {
            openRemote(ip)
        } catch (e: NotPairedException) {
            // The TV forgot us (reset, or "clear data" on the TV), or this phone lost its certificate. Pair again.
            Log.d(TAG, "TV doesn't know us, pairing again")
            pair(ip)
            openRemote(ip)
        }
        return tv.copy(pairingKey = ANDROID_TV_PAIRED, name = tv.name.ifBlank { deviceName ?: "" })
    }

    override suspend fun sendKey(key: RemoteKey) {
        when (key) {
            // Apps open with a link; the TV picks the app that handles it.
            RemoteKey.YOUTUBE -> openApp("https://www.youtube.com")
            RemoteKey.NETFLIX -> openApp("https://www.netflix.com/title")
            else -> send(RemoteMsg.key(keyCodeFor(key)))
        }
    }

    private suspend fun openApp(link: String) {
        if (features and RemoteMsg.FEATURE_APP_LINK == 0) {
            Log.w(TAG, "This TV doesn't open apps from a remote")
            return
        }
        send(RemoteMsg.appLink(link))
    }

    override suspend fun sendText(text: String) {
        if (features and RemoteMsg.FEATURE_IME == 0) {
            throw TypingNotSupportedException("This TV doesn't take typing from the phone.")
        }
        if (!textBoxSeen) {
            throw TypingNotSupportedException("Open a search or text box on the TV first, then type.")
        }
        send(RemoteMsg.typeText(text, imeCounter, fieldCounter))
    }

    override fun disconnect() {
        val s = socket
        socket = null                                  // set first, so the reader knows it wasn't a drop
        runCatching { s?.close() }
    }

    // Our key names → Android key codes. Kotlin checks that every RemoteKey is listed here.
    private fun keyCodeFor(key: RemoteKey): Int = when (key) {
        RemoteKey.POWER -> AndroidKeyCode.POWER        // turns it on or off (Google TV keeps its Wi-Fi on in standby)
        RemoteKey.VOLUME_UP -> AndroidKeyCode.VOLUME_UP
        RemoteKey.VOLUME_DOWN -> AndroidKeyCode.VOLUME_DOWN
        RemoteKey.MUTE -> AndroidKeyCode.VOLUME_MUTE
        RemoteKey.UP -> AndroidKeyCode.DPAD_UP
        RemoteKey.DOWN -> AndroidKeyCode.DPAD_DOWN
        RemoteKey.LEFT -> AndroidKeyCode.DPAD_LEFT
        RemoteKey.RIGHT -> AndroidKeyCode.DPAD_RIGHT
        RemoteKey.OK -> AndroidKeyCode.DPAD_CENTER
        RemoteKey.BACK -> AndroidKeyCode.BACK
        RemoteKey.HOME -> AndroidKeyCode.HOME
        RemoteKey.PLAY_PAUSE -> AndroidKeyCode.MEDIA_PLAY_PAUSE   // a real toggle, unlike LG
        RemoteKey.CHANNEL_UP -> AndroidKeyCode.CHANNEL_UP
        RemoteKey.CHANNEL_DOWN -> AndroidKeyCode.CHANNEL_DOWN
        RemoteKey.SETTINGS -> AndroidKeyCode.SETTINGS
        RemoteKey.INPUT -> AndroidKeyCode.TV_INPUT
        RemoteKey.RED -> AndroidKeyCode.PROG_RED
        RemoteKey.GREEN -> AndroidKeyCode.PROG_GREEN
        RemoteKey.YELLOW -> AndroidKeyCode.PROG_YELLOW
        RemoteKey.BLUE -> AndroidKeyCode.PROG_BLUE
        RemoteKey.REWIND -> AndroidKeyCode.MEDIA_REWIND
        RemoteKey.STOP -> AndroidKeyCode.MEDIA_STOP
        RemoteKey.FAST_FORWARD -> AndroidKeyCode.MEDIA_FAST_FORWARD
        RemoteKey.YOUTUBE, RemoteKey.NETFLIX -> error("apps are opened with a link")
    }

    // --- Pairing (port 6467) ------------------------------------------------------------

    // The TV shows a 6-character code; the person types it in our dialog; we send the proof.
    // If the TV says the code was wrong, it shows a new one and we ask again (up to 3 times).
    private suspend fun pair(ip: String) {
        var wrongBefore = false
        repeat(MAX_CODE_TRIES) {
            val s = openTls(ip, PAIRING_PORT)
            try {
                s.soTimeout = 10_000
                // The handshake: hello → options → configuration. After the last answer, the code is on the TV.
                exchangePolo(s, Polo.pairingRequest(CLIENT_NAME), Polo.PAIRING_REQUEST_ACK)
                exchangePolo(s, Polo.options(), Polo.OPTIONS)
                exchangePolo(s, Polo.configuration(), Polo.CONFIGURATION_ACK)

                val ours = AndroidTvCertificate.publicKey()
                val theirs = s.session.peerCertificates.firstOrNull()?.publicKey as? RSAPublicKey
                    ?: throw IOException("The TV's certificate isn't RSA")

                // Ask until the code passes its own check (the first 2 characters check the rest).
                var secret: ByteArray? = null
                while (secret == null) {
                    val typed = askCode.ask(wrongBefore)
                        ?: throw TvRefusedException("Pairing was cancelled. Tap Try again to get a new code on the TV.")
                    secret = pairingSecret(ours, theirs, cleanPairingCode(typed))
                    if (secret == null) wrongBefore = true     // mistyped: the TV still shows the same code
                }
                exchangePolo(s, Polo.secret(secret), Polo.SECRET_ACK)
                Log.d(TAG, "Paired")
                return
            } catch (e: WrongCodeException) {
                Log.d(TAG, "The TV said the code was wrong")
                wrongBefore = true                             // loop: a new connection makes the TV show a new code
            } finally {
                runCatching { s.close() }
            }
        }
        throw TvRefusedException("Code was wrong, try again. Tap Try again to get a new code on the TV.")
    }

    // Sends one pairing message and reads the TV's answer, which must contain `expected`.
    private suspend fun exchangePolo(s: SSLSocket, message: ByteArray, expected: Int) {
        val answer = closeOnCancel(s) {
            writeFramed(s.outputStream, message)
            ProtoMessage(readFramed(s.inputStream))
        }
        when (answer.int(Polo.STATUS)) {
            Polo.STATUS_OK -> Unit
            Polo.STATUS_BAD_SECRET -> throw WrongCodeException()
            else -> throw IOException("The TV answered with status ${answer.int(Polo.STATUS)}")
        }
        if (!answer.has(expected)) throw IOException("Unexpected pairing answer from the TV")
    }

    // --- Remote control (port 6466) -----------------------------------------------------

    // Opens the control connection and waits until the TV says it's ready.
    private suspend fun openRemote(ip: String) {
        features = 0
        textBoxSeen = false
        val s = try {
            openTls(ip, REMOTE_PORT)
        } catch (e: SSLException) {
            throw NotPairedException(e)                // the TV refused our certificate during the handshake
        }
        // The TV pings every 5 seconds. Nothing for 16 seconds = the TV is gone (read times out).
        s.soTimeout = 16_000
        val ready = CompletableDeferred<Unit>()
        socket = s
        // A background thread reads everything the TV sends, for as long as the connection lasts.
        Thread({ readLoop(s, ready) }, "AndroidTvReader").apply { isDaemon = true }.start()
        try {
            withTimeoutOrNull(10_000) { ready.await() } ?: throw IOException("The TV didn't say it was ready")
        } catch (e: Exception) {
            if (socket === s) disconnect()
            throw e
        }
        Log.d(TAG, "Connected")
    }

    private fun readLoop(s: SSLSocket, ready: CompletableDeferred<Unit>) {
        var configured = false                         // the TV said hello: it knows our certificate
        try {
            while (true) {
                val m = ProtoMessage(readFramed(s.inputStream))
                if (m.has(RemoteMsg.CONFIGURE)) configured = true
                handle(s, m, ready)
            }
        } catch (e: Exception) {
            when {
                // Closed before hello: TLS failed or the TV hung up on an unknown certificate.
                !ready.isCompleted && !configured && (e is SSLException || e is EOFException) ->
                    ready.completeExceptionally(NotPairedException(e))
                !ready.isCompleted -> ready.completeExceptionally(e)
                socket === s -> {                      // it was working, then stopped: a drop, not our disconnect()
                    Log.d(TAG, if (e is SocketTimeoutException) "No ping from the TV, dropped" else "Dropped: ${e.message}")
                    disconnect()
                    dropListener?.invoke()
                }
            }
        }
    }

    // Answers the TV's messages. Runs on the reader thread.
    private fun handle(s: SSLSocket, m: ProtoMessage, ready: CompletableDeferred<Unit>) {
        when {
            m.has(RemoteMsg.CONFIGURE) -> {
                val c = m.message(RemoteMsg.CONFIGURE)
                features = (c?.int(1) ?: 0) and RemoteMsg.OUR_FEATURES
                c?.message(2)?.let { info ->               // device_info: model (1), vendor (2)
                    val name = listOfNotNull(info.string(2), info.string(1)).filter { it.isNotBlank() }.joinToString(" ")
                    if (name.isNotBlank()) deviceName = name
                }
                write(s, RemoteMsg.configure(features))
            }
            m.has(RemoteMsg.SET_ACTIVE) -> write(s, RemoteMsg.setActive(features))
            m.has(RemoteMsg.PING_REQUEST) ->
                write(s, RemoteMsg.pingResponse(m.message(RemoteMsg.PING_REQUEST)?.long(1) ?: 0))
            m.has(RemoteMsg.START) -> ready.complete(Unit)     // ready for keys
            m.has(RemoteMsg.IME_KEY_INJECT) -> {               // a text box got focus on the TV
                val inject = m.message(RemoteMsg.IME_KEY_INJECT)
                inject?.message(1)?.int(1)?.let { imeCounter = it }
                inject?.message(2)?.int(1)?.let { fieldCounter = it }
                textBoxSeen = true
            }
            m.has(RemoteMsg.IME_SHOW_REQUEST) -> {             // the TV shows its keyboard
                m.message(RemoteMsg.IME_SHOW_REQUEST)?.message(2)?.int(1)?.let { fieldCounter = it }
                textBoxSeen = true
            }
            m.has(RemoteMsg.IME_BATCH_EDIT) -> {
                val edit = m.message(RemoteMsg.IME_BATCH_EDIT)
                if (imeCounter == 0) edit?.int(1)?.let { imeCounter = it }
                if (fieldCounter == 0) edit?.int(2)?.let { fieldCounter = it }
            }
            m.has(RemoteMsg.ERROR) -> Log.w(TAG, "The TV reported an error")
        }
    }

    // --- Sockets ------------------------------------------------------------------------

    private suspend fun send(message: ByteArray) {
        val s = socket ?: throw IOException("Not connected")
        withContext(Dispatchers.IO) { write(s, message) }
    }

    private fun write(s: SSLSocket, message: ByteArray) = synchronized(writeLock) { writeFramed(s.outputStream, message) }

    // Opens a TLS connection to the TV, showing our certificate. Only to home-network IPs.
    private suspend fun openTls(ip: String, port: Int): SSLSocket = withContext(Dispatchers.IO) {
        require(isLocalIp(ip))
        val plain = Socket()
        closeOnCancel(plain) { plain.connect(InetSocketAddress(ip, port), 4_000) }  // fails fast if the TV isn't there
        val tls = tvSslContext(AndroidTvCertificate.keyManagers()).socketFactory
            .createSocket(plain, ip, port, true) as SSLSocket
        tls.soTimeout = 8_000
        closeOnCancel(tls) { tls.startHandshake() }
        tls
    }

    // Socket calls block and don't notice when the coroutine is cancelled (the user switched TVs).
    // This closes the socket on cancel, which makes the blocked call stop at once.
    private suspend fun <T> closeOnCancel(s: Socket, block: () -> T): T = coroutineScope {
        val finished = AtomicBoolean(false)            // read from two coroutines, so an "atomic" (thread-safe) flag
        val watcher = launch {
            try {
                awaitCancellation()
            } finally {
                if (!finished.get()) runCatching { s.close() }
            }
        }
        try {
            withContext(Dispatchers.IO) { block() }
        } finally {
            finished.set(true)
            watcher.cancel()
        }
    }
}
