package com.aheggy.tvremote.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aheggy.tvremote.Connection
import com.aheggy.tvremote.TvManager
import com.aheggy.tvremote.UiState
import com.aheggy.tvremote.tv.FoundTv
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.TvBrand
import com.aheggy.tvremote.tv.isSameTvAs
import com.aheggy.tvremote.tv.isSaved

// Space around the edge of the permission card and the fixer. (The remote scales its own padding.)
private val SCREEN_PADDING = 16.dp

// Android 17 (API 37) asks the user before an app may reach devices on the home network.
private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

private fun hasLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 37 || // older Android: allowed automatically
        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

// The whole app screen: the remote, filling exactly one screen (it never scrolls).
// The TV list (saved TVs + TVs found on the Wi-Fi) slides up over it as a bottom sheet.
// The permission card and the connection fixer are separate screens that take the remote's place.
@Composable
fun AppScreen(modifier: Modifier = Modifier, manager: TvManager = viewModel()) {
    val state by manager.state.collectAsState()
    val context = LocalContext.current

    var hasPermission by remember { mutableStateOf(hasLocalNetworkPermission(context)) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }
    // Ask once when the screen first appears, if needed.
    LaunchedEffect(Unit) {
        if (!hasPermission) askPermission.launch(LOCAL_NETWORK_PERMISSION)
    }
    // As soon as we may use the network, open the last TV.
    LaunchedEffect(hasPermission) {
        if (hasPermission) manager.start()
    }

    Box(modifier.fillMaxSize()) {
        when {
            !hasPermission -> ScrollingPage {
                PermissionCard(
                    onAllow = { askPermission.launch(LOCAL_NETWORK_PERMISSION) },
                    onOpenSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        // After allowing it there, tapping "Allow" here picks it up.
                        context.startActivity(intent)
                    },
                )
            }
            state.fixerOpen -> ScrollingPage {
                FixerScreen(
                    state = state,
                    onFindTvs = manager::findTvs,
                    onPickFound = manager::connectToFound,
                    onConnectIp = manager::connectToIp,
                    onClose = manager::closeFixer,
                )
            }
            else -> RemoteScreen(
                status = topStatus(state),
                connected = state.connection == Connection.Connected,
                onPress = manager::press,
                onStatusClick = manager::changeTv,        // opens the TV list (and searches again)
                onType = manager::typeText,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    // Google TV pairing: the TV shows a code, the person types it here.
    state.codeRequest?.let { request ->
        PairingCodeDialog(
            wrongBefore = request.wrongBefore,
            onSubmit = manager::submitCode,
            onCancel = manager::cancelCode,
        )
    }

    // A short message, shown once at the bottom of the screen (for example "Open a search box on the TV first").
    LaunchedEffect(state.notice) {
        state.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            manager.noticeShown()
        }
    }

    // choosingTv is true on first launch (no TV yet), after tapping the status, or after deleting the TV in use.
    if (hasPermission && !state.fixerOpen && state.choosingTv) {
        TvListSheet(
            state = state,
            onDismiss = manager::cancelChangeTv,
            onFindTvs = manager::findTvs,
            onPickFound = manager::connectToFound,
            onPickSaved = manager::switchTo,
            onRenameTv = manager::renameTv,
            onDeleteTv = manager::deleteTv,
            onOpenFixer = manager::openFixer,
            onRetry = manager::retry,
        )
    }
}

// What the middle of the remote's top row says, from the manager's state.
private fun topStatus(state: UiState): TopStatus {
    val tv = state.tv
    val c = state.connection
    return when {
        tv != null && c == Connection.Connected -> TopStatus(tvName(tv), "Connected", StatusSign.GREEN)
        tv != null && c == Connection.Connecting -> TopStatus(
            tvName(tv),
            when {
                state.waking -> "Turning the TV on..."
                state.codeRequest != null -> "Type the code shown on your TV"
                tv.pairingKey == null -> firstPairingHint(tv.brand)
                else -> "Connecting..."
            },
            StatusSign.BUSY,
        )
        state.scanning -> TopStatus("Searching for TVs...", null, StatusSign.BUSY)
        tv == null -> TopStatus("Choose a TV", "Tap to see TVs on your Wi-Fi", StatusSign.RED)
        c is Connection.Failed -> TopStatus(tvName(tv), "Not connected. Tap for help", StatusSign.RED)
        else -> TopStatus(tvName(tv), "Disconnected", StatusSign.RED)
    }
}

// What to do on the TV the first time, by brand.
private fun firstPairingHint(brand: TvBrand): String = when (brand) {
    TvBrand.LG -> "Press Accept on the TV"
    TvBrand.SAMSUNG -> "Press Allow on your TV"
    TvBrand.GOOGLE_TV -> "Pairing with the TV..."      // then the code dialog opens
}

// "Type the code shown on your TV": Google TV pairing. The code is 6 characters, 0-9 and A-F.
@Composable
private fun PairingCodeDialog(wrongBefore: Boolean, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var code by rememberSaveable(wrongBefore) { mutableStateOf("") }
    // Only 0-9 and A-F, at most 6, in capitals like on the TV.
    val clean = { typed: String -> typed.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6) }
    AlertDialog(
        onDismissRequest = {},                          // only Cancel closes it, so a stray tap doesn't stop pairing
        title = { Text("Type the code shown on your TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = clean(it) },
                    placeholder = { Text("A1B2C3") },
                    singleLine = true,
                    isError = wrongBefore,
                    supportingText = { Text(if (wrongBefore) "Code was wrong, try again." else "6 letters and numbers.") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(code) }, enabled = code.length == 6) { Text("Pair") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

// The TV's saved name, or "My TV" if no name is known yet.
private fun tvName(tv: SavedTv): String = tv.name.ifBlank { "My TV" }

// For screens that can be longer than the phone (permission card, connection fixer). The remote never uses this.
@Composable
private fun ScrollingPage(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SCREEN_PADDING),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        content()
    }
}

// Explains why we need the "nearby devices" permission.
@Composable
private fun PermissionCard(onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Allow access to your TV", style = MaterialTheme.typography.titleMedium)
            Text("This app talks to your TV over your home Wi-Fi. Android needs your OK for that. Nothing leaves your home network.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAllow) { Text("Allow") }
                TextButton(onClick = onOpenSettings) { Text("Open settings") }
            }
        }
    }
}

// The TV list as a bottom sheet: a panel that slides up over the remote. Swipe it down (or tap outside) to close.
// Shows why the connection failed (if it did), the saved TVs, and the other TVs found on the Wi-Fi.
@OptIn(ExperimentalMaterial3Api::class)   // ModalBottomSheet is still marked "experimental" in Material 3
@Composable
private fun TvListSheet(
    state: UiState,
    onDismiss: () -> Unit,
    onFindTvs: () -> Unit,
    onPickFound: (FoundTv) -> Unit,
    onPickSaved: (SavedTv) -> Unit,
    onRenameTv: (SavedTv, String) -> Unit,
    onDeleteTv: (SavedTv) -> Unit,
    onOpenFixer: () -> Unit,
    onRetry: () -> Unit,
) {
    // skipPartiallyExpanded: open the sheet all the way at once (no half-open step).
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        // The list may be long (many TVs), so the sheet itself can scroll. The remote behind it never does.
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tv = state.tv
            val c = state.connection
            // The last connection failed: say why, and offer to try again or get help.
            if (tv != null && c is Connection.Failed) {
                Text(displayName(tv), style = MaterialTheme.typography.titleMedium)
                Text(c.message, color = MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRetry) { Text("Try again") }
                    TextButton(onClick = onOpenFixer) { Text("Help me connect") }
                }
                Spacer(Modifier.height(8.dp))
            }
            val hasSaved = state.savedTvs.isNotEmpty()
            // Two pages in one sheet: "Your TVs" and "Add TV" (TVs found on the Wi-Fi).
            // With no saved TV yet (first launch), go straight to "Add TV".
            var adding by remember { mutableStateOf(false) }
            if (hasSaved && !adding) {
                SavedTvList(
                    saved = state.savedTvs,
                    current = tv,
                    // Online: the TV we're connected to, or one the last Wi-Fi scan saw.
                    isOnline = { saved ->
                        (tv?.isSameTvAs(saved) == true && c == Connection.Connected) ||
                            state.foundTvs.any { it.isSaved(listOf(saved)) }
                    },
                    onPick = onPickSaved,              // disconnects the current TV and connects this one
                    onRename = onRenameTv,
                    onDelete = onDeleteTv,
                    onAddTv = { adding = true; onFindTvs() },
                )
            } else {
                if (hasSaved) TextButton(onClick = { adding = false }) { Text("‹ Your TVs") }
                FoundTvList(
                    title = if (hasSaved) "Add a TV on your Wi-Fi" else "TVs on your Wi-Fi",
                    found = state.foundTvs.filterNot { it.isSaved(state.savedTvs) },  // saved ones are on the other page
                    state = state,
                    onFindTvs = onFindTvs,
                    onPick = onPickFound,
                    onOpenFixer = onOpenFixer,
                )
            }
        }
    }
}

// TVs the Wi-Fi scan found (and not saved yet). Tap one to connect.
@Composable
private fun FoundTvList(
    title: String,
    found: List<FoundTv>,
    state: UiState,
    onFindTvs: () -> Unit,
    onPick: (FoundTv) -> Unit,
    onOpenFixer: () -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    when {
        state.scanning -> Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Text("Searching for TVs...")
        }
        found.isEmpty() && state.scannedOnce -> {
            Text(
                if (state.savedTvs.isNotEmpty()) "No other TVs found."
                else "No TVs found on Wi-Fi. Check that the TV is on and on the same Wi-Fi as this phone. " +
                    "On LG, turn on \"LG Connect Apps\" in the TV's settings.",
                style = MaterialTheme.typography.bodySmall
            )
            // Shown only when the scan found nothing new: opens the step-by-step help.
            Button(onClick = onOpenFixer) { Text("Can't find your TV?") }
        }
        else -> found.forEach { found ->
            FoundTvRow(tv = found, onClick = { onPick(found) })
        }
    }
    if (!state.scanning) TextButton(onClick = onFindTvs) { Text("Search again") }
}

// One TV in the found list. Also used in the connection fixer (step 2).
@Composable
fun FoundTvRow(tv: FoundTv, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            // Top line: the TV's own name if it told us, else the brand
            Text(tv.name.ifBlank { brandName(tv.brand) }, style = MaterialTheme.typography.titleSmall)
            // Bottom line: the brand (if the name is shown above) and the IP, smaller
            val brand = if (tv.name.isNotBlank()) brandName(tv.brand) + " · " else ""
            Text(brand + tv.ipAddress, style = MaterialTheme.typography.bodySmall)
        }
    }
}
