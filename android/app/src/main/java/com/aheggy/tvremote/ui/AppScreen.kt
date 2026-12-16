package com.aheggy.tvremote.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.aheggy.tvremote.tv.FoundTv
import com.aheggy.tvremote.tv.SavedTv
import com.aheggy.tvremote.tv.isSaved
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aheggy.tvremote.Connection
import com.aheggy.tvremote.TvManager
import com.aheggy.tvremote.UiState

// Space around the screen's edge.
private val SCREEN_PADDING = 16.dp

// The remote never gets shorter than this; on smaller screens the page scrolls instead.
// (All rows except the D-pad ≈ 470 dp, plus the smallest D-pad, 180 dp.)
private val REMOTE_MIN_HEIGHT = 650.dp

// Android 17 (API 37) asks the user before an app may reach devices on the home network.
private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

private fun hasLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 37 || // older Android: allowed automatically
        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

// The whole app screen: the TV card on top, the remote below.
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

    // BoxWithConstraints: a Box that tells its content how much room it has (maxWidth, maxHeight).
    // We use it to make the remote exactly one screen tall.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val remoteHeight = max(maxHeight - SCREEN_PADDING * 2, REMOTE_MIN_HEIGHT)
        // The page scrolls only when it must: when the TV card sits above the remote, or on a very small phone.
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SCREEN_PADDING),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (!hasPermission) {
                PermissionCard(
                    onAllow = { askPermission.launch(LOCAL_NETWORK_PERMISSION) },
                    onOpenSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        // After allowing it there, tapping "Allow" here picks it up.
                        context.startActivity(intent)
                    },
                )
            } else if (state.fixerOpen) {
                FixerScreen(
                    state = state,
                    onFindTvs = manager::findTvs,
                    onPickFound = manager::connectToFound,
                    onConnectIp = manager::connectToIp,
                    onClose = manager::closeFixer,
                )
                return@Column                                  // no remote while the fixer is open
            } else if (state.tv == null || state.choosingTv || state.connection != Connection.Connected) {
                // Once connected, the remote's top row shows the TV name and status, so the card hides.
                TvCard(
                    state = state,
                    onFindTvs = manager::findTvs,
                    onPickFound = manager::connectToFound,
                    onPickSaved = manager::switchTo,
                    onRenameTv = manager::renameTv,
                    onDeleteTv = manager::deleteTv,
                    onOpenFixer = manager::openFixer,
                    onRetry = manager::retry,
                    onChangeTv = manager::changeTv,
                    onCancel = manager::cancelChangeTv,
                )
            }
            RemoteScreen(
                tvName = state.tv?.name?.takeIf { it.isNotBlank() } ?: "My TV",   // the saved name, or "My TV" if none
                connected = state.connection == Connection.Connected,
                onPress = manager::press,
                onTvNameClick = manager::changeTv,
                onType = manager::typeText,
                modifier = Modifier.height(remoteHeight),
            )
        }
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

// The TV part: pick a saved TV or one from the Wi-Fi scan, or show which TV we use and how the connection is going.
@Composable
private fun TvCard(
    state: UiState,
    onFindTvs: () -> Unit,
    onPickFound: (FoundTv) -> Unit,
    onPickSaved: (SavedTv) -> Unit,
    onRenameTv: (SavedTv, String) -> Unit,
    onDeleteTv: (SavedTv) -> Unit,
    onOpenFixer: () -> Unit,
    onRetry: () -> Unit,
    onChangeTv: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val tv = state.tv
            if (tv == null || state.choosingTv) {
                val hasSaved = state.savedTvs.isNotEmpty()
                if (hasSaved) {
                    SavedTvList(
                        saved = state.savedTvs,
                        current = tv,
                        onPick = onPickSaved,
                        onRename = onRenameTv,
                        onDelete = onDeleteTv,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                FoundTvList(
                    title = if (hasSaved) "Other TVs on your Wi-Fi" else "TVs on your Wi-Fi",
                    found = state.foundTvs.filterNot { it.isSaved(state.savedTvs) },  // saved ones are listed above
                    state = state,
                    onFindTvs = onFindTvs,
                    onPick = onPickFound,
                    onOpenFixer = onOpenFixer,
                    onCancel = if (tv != null) onCancel else null,  // only when there's a TV to go back to
                )
                return@Column
            }

            Text(displayName(tv), style = MaterialTheme.typography.titleMedium)
            Text(tv.ipAddress, style = MaterialTheme.typography.bodySmall)

            when (val c = state.connection) {
                Connection.Idle -> {}
                Connection.Connecting -> Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.padding(4.dp))
                    Text(
                        if (tv.pairingKey == null) "Connecting… Look at the TV and press Accept."
                        else "Connecting…"
                    )
                }
                Connection.Connected -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Connected", color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = onChangeTv) { Text("Change TV") }
                }
                is Connection.Failed -> {
                    Text(c.message, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) { Text("Try again") }
                        OutlinedButton(onClick = onChangeTv) { Text("Change TV") }
                    }
                    TextButton(onClick = onOpenFixer) { Text("Help me connect") }
                }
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
    onCancel: (() -> Unit)?,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    when {
        state.scanning -> Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Text("Looking for TVs…")
        }
        found.isEmpty() && state.scannedOnce -> {
            Text(
                if (state.savedTvs.isNotEmpty()) "No other TVs found."
                else "No TVs found. Check that the TV is on and on the same Wi-Fi as this phone. " +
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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.scanning) TextButton(onClick = onFindTvs) { Text("Search again") }
        if (onCancel != null) TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

// One TV in the found list. Also used in the connection fixer (step 2).
@Composable
fun FoundTvRow(tv: FoundTv, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            // Top line: the TV's name
            Text(brandName(tv.brand), style = MaterialTheme.typography.titleSmall)
            // Bottom line: the IP, smaller
            Text(tv.ipAddress, style = MaterialTheme.typography.bodySmall)
        }
    }
}
