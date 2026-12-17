package com.aheggy.tvremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.aheggy.tvremote.UiState
import com.aheggy.tvremote.tv.FoundTv
import com.aheggy.tvremote.tv.WifiCheck
import com.aheggy.tvremote.tv.wifiChecks

// The connection fixer: checks, in order, why the TV can't be found (see CLAUDE.md).
@Composable
fun FixerScreen(
    state: UiState,
    onFindTvs: () -> Unit,
    onPickFound: (FoundTv) -> Unit,
    onConnectIp: (String) -> Unit,
    onClose: () -> Unit,
) {
    // The phone's Back gesture closes the fixer instead of leaving the app.
    BackHandler(onBack = onClose)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Let's find your TV", style = MaterialTheme.typography.headlineSmall)

        // Step 1: listens to the phone's network while the fixer is open, and redraws when it changes.
        val context = LocalContext.current
        val wifi by remember { wifiChecks(context) }.collectAsState(initial = null)
        FixerStep(number = 1, title = "Is this phone on Wi-Fi?") {
            Text(
                when (wifi) {
                    WifiCheck.ON_WIFI -> "✅ Yes, this phone is on Wi-Fi. If it's a guest network, switch to your main Wi-Fi: " +
                        "guest networks often hide TVs."
                    WifiCheck.VPN_ON -> "❌ A VPN is on. It sends this phone's traffic away from your home network, " +
                        "so the TV can't be found. Turn the VPN off while you use the remote."
                    WifiCheck.NOT_ON_WIFI -> "❌ This phone isn't on Wi-Fi. Turn on Wi-Fi and join the same network as your TV. " +
                        "Mobile data can't reach the TV."
                    null -> "Checking…"
                }
            )
        }

        // Step 2: what the scan found right now.
        FixerStep(number = 2, title = "Is the TV on, and on the same Wi-Fi?") {
            Text("Turn the TV on. In the TV's network settings, check it uses the same Wi-Fi name as this phone.")
            when {
                state.scanning -> Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Looking for TVs…")
                }
                state.foundTvs.isEmpty() -> Text("❌ No TV answered on this Wi-Fi.")
                else -> {
                    Text("✅ Found on this Wi-Fi. Tap yours to connect:")
                    state.foundTvs.forEach { found -> FoundTvRow(tv = found, onClick = { onPickFound(found) }) }
                }
            }
            if (!state.scanning) TextButton(onClick = onFindTvs) { Text("Search again") }
        }

        // Step 3: brand settings that hide the TV.
        FixerStep(number = 3, title = "Check the TV's settings") {
            Text(
                "LG: turn on \"LG Connect Apps\". On most LG TVs it's in Settings → Network, " +
                    "or Settings → General → Mobile TV On. Then tap Search again in step 2."
            )
            Text(
                "Samsung: if Deny was pressed once, the TV blocks this app. Go to Settings → General → " +
                    "External Device Manager → Device Connection Manager → Device List, delete \"Steady Remote\", " +
                    "then connect again and press Allow. To turn the TV on from the phone, turn on " +
                    "\"Power on with mobile\" (Settings → General → Network → Expert settings)."
            )
            Text(
                "Google TV (Sony, TCL, Philips, Hisense, Chromecast...): it must be on the same Wi-Fi as this phone. " +
                    "If it still isn't found, restart it (unplug it for 10 seconds)."
            )
        }

        // Step 4: type the IP by hand, for routers that block the search.
        FixerStep(number = 4, title = "Still not found? Type the TV's IP address") {
            IpEntry(error = state.ipError, onConnect = onConnectIp)
            Text(
                "Tip: in your router's settings, give the TV a fixed IP (called \"DHCP reservation\"). " +
                    "Then its address never changes.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        TextButton(onClick = onClose) { Text("Back") }
    }
}

// One numbered step of the fixer. `content` is whatever goes inside the card.
@Composable
private fun FixerStep(number: Int, title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$number. $title", style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

// The box to type the TV's IP address.
@Composable
private fun IpEntry(error: String?, onConnect: (String) -> Unit) {
    // rememberSaveable: keeps what was typed even if the phone is rotated.
    var ip by rememberSaveable { mutableStateOf("") }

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
    Button(onClick = { onConnect(ip) }, enabled = ip.isNotBlank()) { Text("Connect") }
}
