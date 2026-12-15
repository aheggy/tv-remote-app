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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import com.aheggy.tvremote.tv.FoundTv
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aheggy.tvremote.Connection
import com.aheggy.tvremote.TvManager
import com.aheggy.tvremote.tv.TvBrand
import com.aheggy.tvremote.UiState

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

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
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
        } else {
            TvCard(
                state = state,
                onConnect = manager::connectToIp,
                onFindTvs = manager::findTvs,
                onPickFound = manager::connectToFound,
                onRetry = manager::retry,
                onChangeTv = manager::changeTv,
                onCancel = manager::cancelChangeTv,
            )
        }
        RemoteScreen(onPress = manager::press, enabled = state.connection == Connection.Connected)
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

// The TV part: type an IP, or show which TV we use and how the connection is going.
@Composable
private fun TvCard(
    state: UiState,
    onConnect: (String) -> Unit,
    onFindTvs: () -> Unit,
    onPickFound: (FoundTv) -> Unit,
    onRetry: () -> Unit,
    onChangeTv: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val tv = state.tv
            if (tv == null || state.typingIp) {
                FoundTvList(state = state, onFindTvs = onFindTvs, onPick = onPickFound)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                IpEntry(
                    error = state.ipError,
                    onConnect = onConnect,
                    onCancel = if (tv != null) onCancel else null,
                )
                return@Column
            }

            Text(tv.name.ifBlank { "LG TV" }, style = MaterialTheme.typography.titleMedium)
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
                }
            }
        }
    }
}

// TVs the Wi-Fi scan found. Tap one to connect.
@Composable
private fun FoundTvList(state: UiState, onFindTvs: () -> Unit, onPick: (FoundTv) -> Unit) {
    Text("TVs on your Wi-Fi", style = MaterialTheme.typography.titleMedium)
    when {
        state.scanning -> Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Text("Looking for TVs…")
        }
        state.foundTvs.isEmpty() && state.scannedOnce -> Text(
            "No TVs found. Check that the TV is on and on the same Wi-Fi as this phone. " +
                "On LG, turn on \"LG Connect Apps\" in the TV's settings.",
            style = MaterialTheme.typography.bodySmall
        )
        else -> state.foundTvs.forEach { found ->
            FoundTvRow(tv = found, onClick = { onPick(found) })
        }
    }
    if (!state.scanning) {
        TextButton(onClick = onFindTvs) { Text("Search again") }
    }
}

// One TV in the found list.
@Composable
private fun FoundTvRow(tv: FoundTv, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            // Top line: the TV's name
            Text(
                if (tv.brand == TvBrand.LG) "LG TV" else "TV",
                style = MaterialTheme.typography.titleSmall
            )
            // Bottom line: the IP, smaller
            Text(tv.ipAddress, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// The box to type the TV's IP address.
@Composable
private fun IpEntry(error: String?, onConnect: (String) -> Unit, onCancel: (() -> Unit)?) {
    // rememberSaveable: keeps what was typed even if the phone is rotated.
    var ip by rememberSaveable { mutableStateOf("") }

    Text("Or type the TV's IP address", style = MaterialTheme.typography.titleSmall)
    Text(
        "Find it on the TV: Settings → Network → Wi-Fi (or Wired) → Advanced settings.",
        style = MaterialTheme.typography.bodySmall
    )
    OutlinedTextField(
        value = ip,
        onValueChange = { ip = it },
        label = { Text("TV IP address") },
        placeholder = { Text("192.168.1.50") },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onConnect(ip) }),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onConnect(ip) }, enabled = ip.isNotBlank()) { Text("Connect") }
        if (onCancel != null) TextButton(onClick = onCancel) { Text("Cancel") }
    }
}
