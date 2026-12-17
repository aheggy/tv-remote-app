package com.aheggy.tvremote

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aheggy.tvremote.data.SavedTvStore
import com.aheggy.tvremote.tv.FoundTv
import com.aheggy.tvremote.tv.LgDriver
import com.aheggy.tvremote.tv.SsdpScanner
import com.aheggy.tvremote.tv.RemoteKey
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
)

// The TV manager: the screen calls this, and this hands each press to the right brand's driver.
// It's a ViewModel, so it survives screen rotation and keeps the connection open.
class TvManager(app: Application) : AndroidViewModel(app) {
    private val store = SavedTvStore(app)
    private val scanner = SsdpScanner(app)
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
                name = "",
                ipAddress = found.ipAddress,
                uniqueId = found.uniqueId,
                pairingKey = null,
                lastUsedAt = System.currentTimeMillis(),
                brand = found.brand,
            )).copy(ipAddress = found.ipAddress, uniqueId = found.uniqueId)  // keep the newest IP and the ID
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
                name = "",               // the driver fills in the TV's model name
                ipAddress = ip,
                uniqueId = "",           // filled in by discovery in Phase 3
                pairingKey = null,
                lastUsedAt = System.currentTimeMillis(),
                // The only brand so far. When Samsung / Google TV arrive, the fixer must ask the brand
                // (or try each driver), because a typed IP doesn't say which TV it is.
                brand = TvBrand.LG,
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
            } catch (e: Exception) {
                Log.d(TAG, "Typing failed: ${e.message}")   // for example, no text box open on the TV
            }
        }
    }

    // A remote button was pressed.
    fun press(key: RemoteKey) {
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
            else it.copy(tv = tv, connection = Connection.Connecting, choosingTv = false, ipError = null, fixerOpen = false)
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
                _state.update { it.copy(tv = connected, connection = Connection.Connected) }
                thenSend?.let { runCatching { d.sendKey(it) } }
            } catch (e: CancellationException) {
                d.disconnect()
                throw e
            } catch (e: TvRefusedException) {
                fail(e.message ?: "The TV said no.")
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
                    "Couldn't reach the TV at ${tv.ipAddress}. Check that the TV is on " +
                        "and on the same Wi-Fi as this phone${brandTip(tv.brand)}."
                )
            }
        }
    }

    // The TV setting that most often blocks phone remotes, by brand (end of the "couldn't reach" message).
    private fun brandTip(brand: TvBrand): String = when (brand) {
        TvBrand.LG -> ", and that \"LG Connect Apps\" is on in the TV's settings"
        TvBrand.SAMSUNG, TvBrand.GOOGLE_TV -> ""   // tips added with their drivers (Phase 4)
    }

    private fun fail(message: String) = _state.update { it.copy(connection = Connection.Failed(message)) }

    // One driver per brand. Adding a brand means one new line here, never a screen change.
    private fun driverFor(brand: TvBrand): TvDriver = when (brand) {
        TvBrand.LG -> LgDriver()
        TvBrand.SAMSUNG, TvBrand.GOOGLE_TV -> error("$brand isn't supported yet")
    }

    override fun onCleared() {
        driver?.setDropListener(null)
        driver?.disconnect()
    }
}
