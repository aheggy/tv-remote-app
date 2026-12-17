package com.aheggy.tvremote

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aheggy.tvremote.data.SavedTvStore
import com.aheggy.tvremote.tv.FoundTv
import com.aheggy.tvremote.tv.LgDriver
import com.aheggy.tvremote.tv.PairingCodeAsker
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.tv.SamsungDriver
import com.aheggy.tvremote.tv.TvOffException
import com.aheggy.tvremote.tv.TvScanner
import com.aheggy.tvremote.tv.TypingNotSupportedException
import com.aheggy.tvremote.tv.androidtv.AndroidTvDriver
import com.aheggy.tvremote.tv.detectBrand
import com.aheggy.tvremote.tv.macBytes
import com.aheggy.tvremote.tv.sendWakeOnLan
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.TvBrand
import com.aheggy.tvremote.tv.TvDriver
import com.aheggy.tvremote.tv.TvRefusedException
import com.aheggy.tvremote.tv.findMovedTv
import com.aheggy.tvremote.tv.isSameTvAs
import com.aheggy.tvremote.tv.WifiCheck
import com.aheggy.tvremote.tv.wifiChecks
import com.aheggy.tvremote.tv.isLocalIp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "TvManager"

// How long to wait before each automatic retry when the TV doesn't answer.
private val RETRY_DELAYS_MS = listOf(1_000L, 3_000L, 8_000L)

// After Wake-on-LAN, a Samsung needs some seconds before its network answers.
private const val WAKE_WAIT_MS = 4_000L

// Where we are with the TV.
sealed interface Connection {
    data object Idle : Connection        // not trying yet
    data object Connecting : Connection
    data object Connected : Connection
    data class Failed(val message: String) : Connection
}

// Everything the screen needs to draw itself.
data class UiState(
    val tv: SavedTv? = null,              // the TV we use (or try to)
    val connection: Connection = Connection.Idle,
    val choosingTv: Boolean = false,      // show the "TVs on your Wi-Fi" list
    val ipError: String? = null,          // shown under the IP box in the connection fixer
    val scanning: Boolean = false,        // looking for TVs on the Wi-Fi right now
    val foundTvs: List<FoundTv> = emptyList(),
    val scannedOnce: Boolean = false,     // so "No TVs found" shows only after a real search
    val fixerOpen: Boolean = false,       // show the connection fixer instead of the remote
    val savedTvs: List<SavedTv> = emptyList(),  // every TV the user added, for the "Your TVs" list
    val codeRequest: CodeRequest? = null, // Google TV pairing: show "Type the code shown on your TV"
    val waking: Boolean = false,          // sent Wake-on-LAN, waiting for the TV to come on
    val notice: String? = null,           // a short message to show once (for example "This TV can't take typing")
)

// The pairing-code dialog is open. wrongBefore = the last code was wrong.
data class CodeRequest(val wrongBefore: Boolean)

// The TV manager: the screen calls this, and this hands each press to the right brand's driver.
// It's a ViewModel, so it survives screen rotation and keeps the connection open.
class TvManager(app: Application) : AndroidViewModel(app) {
    private val store = SavedTvStore(app)
    private val scanner = TvScanner(app)
    private var driver: TvDriver? = null
    private var connectJob: Job? = null
    private var scanJob: Job? = null
    private var started = false

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    // Called once the app may use the local network: open the last-used TV.
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            refreshSaved()
            val last = store.lastUsed()
            if (last == null) {
                _state.update { it.copy(choosingTv = true) }
                findTvs()                            // first launch: look for TVs straight away
            } else connect(last)
        }
    }

    // Look for TVs on the Wi-Fi. The screen shows the list as soon as the scan ends.
    fun findTvs() {
        if (scanJob?.isActive == true) return        // already scanning
        scanJob = viewModelScope.launch {
            _state.update { it.copy(scanning = true) }
            val found = scanSafely()
            _state.update { it.copy(scanning = false, foundTvs = found, scannedOnce = true) }
        }
    }

    // Runs the scan; if it can't (for example, Wi-Fi is off), that just means no TVs found.
    private suspend fun scanSafely(): List<FoundTv> = try {
        scanner.scan()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d(TAG, "Scan failed: ${e.message}")
        emptyList()
    }

    // The user tapped a TV in the found list.
    fun connectToFound(found: FoundTv) {
        viewModelScope.launch {
            // Paired before? Reuse the saved TV, so we keep its pairing key and don't ask the TV again.
            // Older saves have no unique ID yet, so also try the IP.
            val saved = store.findByUniqueId(found.uniqueId)
                ?: store.findByIp(found.ipAddress)?.takeIf { it.brand == found.brand }
            val tv = (saved ?: SavedTv(
                name = found.name,             // the TV's own name, if the scan gave one
                ipAddress = found.ipAddress,
                uniqueId = found.uniqueId,
                pairingKey = null,
                lastUsedAt = System.currentTimeMillis(),
                brand = found.brand,
            )).copy(
                ipAddress = found.ipAddress,   // keep the newest IP and the ID
                uniqueId = found.uniqueId,
                macAddress = found.macAddress.ifBlank { saved?.macAddress.orEmpty() },
            )
            connect(tv)
        }
    }

    // The user typed an IP in the connection fixer (step 4).
    fun connectToIp(typed: String) {
        val ip = typed.trim()
        if (!isLocalIp(ip)) {
            _state.update { it.copy(ipError = "That doesn't look like a home Wi-Fi address. It looks like 192.168.1.50.") }
            return
        }
        viewModelScope.launch {
            // Already saved? Reuse it, so we keep its pairing key and don't ask the TV again.
            val tv = store.findByIp(ip) ?: SavedTv(
                name = "",               // the driver fills in the TV's name
                ipAddress = ip,
                uniqueId = "",           // the Samsung driver fills it in; LG and Google TV get it from a scan
                pairingKey = null,
                lastUsedAt = System.currentTimeMillis(),
                // A typed IP doesn't say the brand, so we knock on each brand's door (BrandProbe.kt).
                brand = detectBrand(ip),
            )
            connect(tv)
        }
    }

    fun retry() {
        _state.value.tv?.let { connect(it) }
    }

    fun changeTv() {
        _state.update { it.copy(choosingTv = true, ipError = null) }
        findTvs()
    }

    fun cancelChangeTv() = _state.update { it.copy(choosingTv = false, ipError = null) }

    // The connection fixer: step-by-step help when the TV can't be found.
    // Opening it also scans again, so step 2 shows what's on the Wi-Fi right now.
    fun openFixer() {
        _state.update { it.copy(fixerOpen = true, ipError = null) }
        findTvs()
    }

    fun closeFixer() = _state.update { it.copy(fixerOpen = false) }

    // --- Saved TVs ---

    // Reads the saved TVs again, so the "Your TVs" list is up to date.
    private suspend fun refreshSaved() {
        val saved = store.all().sortedByDescending { it.lastUsedAt }   // most recently used first
        _state.update { it.copy(savedTvs = saved) }
    }

    // The user tapped a saved TV: switch to it. Its saved key means no new prompt on the TV.
    fun switchTo(tv: SavedTv) {
        val s = _state.value
        // Tapped the TV that's already connected: just go back to the remote, no reconnect.
        if (s.tv?.isSameTvAs(tv) == true && s.connection == Connection.Connected) cancelChangeTv()
        else connect(tv)
    }

    fun renameTv(tv: SavedTv, newName: String) {
        val name = newName.trim()
        if (name.isEmpty()) return
        viewModelScope.launch {
            store.save(tv.copy(name = name))
            refreshSaved()
            // If it's the TV we use now, update it on screen too, so the next save keeps the new name.
            _state.update { s -> if (s.tv?.isSameTvAs(tv) == true) s.copy(tv = s.tv.copy(name = name)) else s }
        }
    }

    fun deleteTv(tv: SavedTv) {
        viewModelScope.launch {
            store.delete(tv)
            refreshSaved()
            if (_state.value.tv?.isSameTvAs(tv) == true) {
                // We deleted the TV we were using: disconnect and show the list to pick another.
                connectJob?.cancel()
                driver?.disconnect()
                driver = null
                _state.update { it.copy(tv = null, connection = Connection.Idle, choosingTv = true) }
                findTvs()
            }
        }
    }

    // Text from the "Type" window: the TV puts it in the text box that's open on screen.
    fun typeText(text: String) {
        val d = driver ?: return
        if (_state.value.connection != Connection.Connected || text.isEmpty()) return
        viewModelScope.launch {
            try {
                d.sendText(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TypingNotSupportedException) {
                showNotice(e.message ?: "This TV can't take typing from the phone.")
            } catch (e: Exception) {
                Log.d(TAG, "Typing failed: ${e.message}")
                showNotice("Couldn't send the text to the TV.")
            }
        }
    }

    // --- Short messages and the pairing code ---

    private fun showNotice(message: String) = _state.update { it.copy(notice = message) }

    // The screen showed the notice: don't show it again.
    fun noticeShown() = _state.update { it.copy(notice = null) }

    // Google TV shows a code; the driver waits here until the person types it (or cancels).
    private var codeAnswer: CompletableDeferred<String?>? = null
    private val codeAsker: PairingCodeAsker = { wrongBefore ->
        val answer = CompletableDeferred<String?>()
        codeAnswer = answer
        _state.update { it.copy(codeRequest = CodeRequest(wrongBefore)) }
        try {
            answer.await()
        } finally {
            codeAnswer = null
            _state.update { it.copy(codeRequest = null) }
        }
    }

    fun submitCode(code: String) {
        codeAnswer?.complete(code)
    }

    fun cancelCode() {
        codeAnswer?.complete(null)
    }

    // A remote button was pressed.
    fun press(key: RemoteKey) {
        if (key == RemoteKey.POWER && _state.value.connection != Connection.Connected) {
            powerOn()
            return
        }
        val d = driver ?: return
        if (_state.value.connection != Connection.Connected) return
        viewModelScope.launch {
            try {
                d.sendKey(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The connection dropped (TV slept, Wi-Fi blinked). Reconnect, then send the press again.
                Log.d(TAG, "Send failed, reconnecting: ${e.message}")
                _state.value.tv?.let { connect(it, thenSend = key) }
            }
        }
    }

    // Power was pressed while not connected: the TV may be off.
    // Samsung turns its network off when off, so we wake it with Wake-on-LAN (needs the MAC we saved),
    // then connect. Without a MAC (LG, Google TV), the TV list opens, as for any key.
    private fun powerOn() {
        val tv = _state.value.tv
        if (tv == null || macBytes(tv.macAddress) == null) {
            changeTv()
            return
        }
        connectJob?.cancel()
        _state.update { it.copy(connection = Connection.Connecting, waking = true) }
        connectJob = viewModelScope.launch {
            Log.d(TAG, "Sending Wake-on-LAN")
            sendWakeOnLan(tv.macAddress, tv.ipAddress)
            delay(WAKE_WAIT_MS)
            connect(tv, retriesLeft = RETRY_DELAYS_MS.size, quiet = true)
        }
    }

    // --- Auto-reconnect ---

    // The connection dropped by itself (TV slept, Wi-Fi blinked): reconnect without waiting for a press.
    private fun onDriverDropped(d: TvDriver) {
        if (driver !== d) return                     // an old driver we already replaced
        driver = null
        val tv = _state.value.tv ?: return
        Log.d(TAG, "Connection dropped, reconnecting")
        connect(tv, retriesLeft = RETRY_DELAYS_MS.size, quiet = true)
    }

    // Try again if the last attempt failed. Called when Wi-Fi comes back and when the app is opened again.
    private fun reconnectIfFailed() {
        val s = _state.value
        if (started && s.tv != null && s.connection is Connection.Failed) {
            Log.d(TAG, "Trying the TV again")
            connect(s.tv, retriesLeft = 1, quiet = true)
        }
    }

    // MainActivity calls this each time the app comes back on screen.
    fun onAppVisible() = reconnectIfFailed()

    init {
        // Watch the phone's network: when Wi-Fi comes back, reconnect to the TV.
        viewModelScope.launch {
            wifiChecks(app).collect { if (it == WifiCheck.ON_WIFI) reconnectIfFailed() }
        }
    }

    // Connects to a TV, saves it, and remembers it as the last used.
    // If the TV doesn't answer:
    //  - it scans once for the same TV at a new IP (rescanned = we already did),
    //  - then, if retriesLeft > 0, waits a little and tries again (a TV that's waking up needs a few seconds).
    // quiet = an automatic reconnect: don't close the TV list or the fixer if the user has them open.
    private fun connect(
        tv: SavedTv,
        thenSend: RemoteKey? = null,
        rescanned: Boolean = false,
        retriesLeft: Int = 0,
        quiet: Boolean = false,
    ) {
        connectJob?.cancel()
        driver?.setDropListener(null)
        driver?.disconnect()
        driver = null
        _state.update {
            if (quiet) it.copy(tv = tv, connection = Connection.Connecting)
            // back to the remote to show progress
            else it.copy(tv = tv, connection = Connection.Connecting, choosingTv = false, ipError = null, fixerOpen = false, waking = false)
        }

        connectJob = viewModelScope.launch {
            val d = driverFor(tv.brand)
            try {
                val connected = d.connect(tv).copy(lastUsedAt = System.currentTimeMillis())
                store.save(connected)
                refreshSaved()
                driver = d
                // The driver calls this from its own thread; launch hops back to the app's main thread.
                d.setDropListener { viewModelScope.launch { onDriverDropped(d) } }
                _state.update { it.copy(tv = connected, connection = Connection.Connected, waking = false) }
                thenSend?.let { runCatching { d.sendKey(it) } }
            } catch (e: CancellationException) {
                d.disconnect()
                throw e
            } catch (e: TvRefusedException) {
                fail(e.message ?: "The TV said no.")
            } catch (e: TvOffException) {
                // It answered, but it's asleep. A Samsung with a saved MAC can be woken with Power.
                if (retriesLeft > 0 && _state.value.waking) {
                    val wait = RETRY_DELAYS_MS[RETRY_DELAYS_MS.size - retriesLeft]
                    delay(wait)                                // still waking up: give it a little longer
                    connect(tv, thenSend, rescanned = true, retriesLeft = retriesLeft - 1, quiet = quiet)
                    return@launch
                }
                fail(offMessage(tv))
            } catch (e: Exception) {
                Log.d(TAG, "Connect failed: ${e.message}")
                // Maybe the router gave the TV a new IP. Look for it by its unique ID, without asking the user.
                val moved = if (rescanned || tv.uniqueId.isBlank()) null else findMovedTv(tv, scanSafely())
                if (moved != null) {
                    Log.d(TAG, "Found the TV at a new IP, reconnecting")
                    connect(tv.copy(ipAddress = moved.ipAddress), thenSend, rescanned = true, retriesLeft, quiet)
                    return@launch
                }
                if (retriesLeft > 0) {
                    // 1 s, then 3 s, then 8 s: gives the TV or the Wi-Fi time to come back.
                    val wait = RETRY_DELAYS_MS[RETRY_DELAYS_MS.size - retriesLeft]
                    Log.d(TAG, "Trying again in ${wait / 1000} s")
                    delay(wait)
                    connect(tv, thenSend, rescanned = true, retriesLeft = retriesLeft - 1, quiet = quiet)
                    return@launch
                }
                fail(
                    if (_state.value.waking) offMessage(tv)
                    else "TV not found on Wi-Fi. Check that the TV is turned on and on the same Wi-Fi as this phone" +
                        "${brandTip(tv.brand)}.${powerTip(tv)}"
                )
            }
        }
    }

    // The TV setting that most often blocks phone remotes, by brand (end of the "not found" message).
    private fun brandTip(brand: TvBrand): String = when (brand) {
        TvBrand.LG -> ", and that \"LG Connect Apps\" is on in the TV's settings"
        TvBrand.SAMSUNG -> ""
        TvBrand.GOOGLE_TV -> ". Restarting the TV or the Chromecast often helps"
    }

    // A Samsung that is off can be woken with Power (Wake-on-LAN), if we know its MAC.
    private fun powerTip(tv: SavedTv): String =
        if (macBytes(tv.macAddress) != null) " If it's off, tap Power to turn it on." else ""

    private fun offMessage(tv: SavedTv): String = when {
        macBytes(tv.macAddress) != null ->
            "TV is off. Tap Power to turn it on. If it doesn't come on, turn on \"Power on with mobile\" " +
                "(or \"Network standby\") in the TV's settings: Settings → General → Network → Expert settings."
        else -> "TV is off. Turn it on with its own remote or button, then tap Try again."
    }

    private fun fail(message: String) =
        _state.update { it.copy(connection = Connection.Failed(message), waking = false) }

    // One driver per brand. Adding a brand means one new line here, never a screen change.
    private fun driverFor(brand: TvBrand): TvDriver = when (brand) {
        TvBrand.LG -> LgDriver()
        TvBrand.SAMSUNG -> SamsungDriver()
        TvBrand.GOOGLE_TV -> AndroidTvDriver(codeAsker)   // asks for the TV's code through the dialog
    }

    override fun onCleared() {
        cancelCode()
        driver?.setDropListener(null)
        driver?.disconnect()
    }
}
