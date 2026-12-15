package com.aheggy.tvremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.aheggy.tvremote.tv.WifiCheck
import com.aheggy.tvremote.tv.wifiChecks
import androidx.compose.ui.unit.dp

// The connection fixer: checks, in order, why the TV can't be found (see CLAUDE.md).
// First version: the steps are listed; the real checks come one step at a time.
@Composable
fun FixerScreen(onClose: () -> Unit) {
    // The phone's Back gesture closes the fixer instead of leaving the app.
    BackHandler(onBack = onClose)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Let's find your TV", style = MaterialTheme.typography.headlineSmall)

        // Listens to the phone's network while the fixer is open, and redraws when it changes.
        val context = LocalContext.current
        val wifi by remember { wifiChecks(context) }.collectAsState(initial = null)
        FixerStep(
            number = 1,
            title = "Is this phone on Wi-Fi?",
            body = when (wifi) {
                WifiCheck.ON_WIFI -> "✅ Yes, this phone is on Wi-Fi. If it's a guest network, switch to your main Wi-Fi: " +
                    "guest networks often hide TVs."
                WifiCheck.VPN_ON -> "❌ A VPN is on. It sends this phone's traffic away from your home network, " +
                    "so the TV can't be found. Turn the VPN off while you use the remote."
                WifiCheck.NOT_ON_WIFI -> "❌ This phone isn't on Wi-Fi. Turn on Wi-Fi and join the same network as your TV. " +
                    "Mobile data can't reach the TV."
                null -> "Checking…"
            },
        )
        FixerStep(
            number = 2,
            title = "Is the TV on, and on the same Wi-Fi?",
            body = "Turn the TV on. On the TV, open the network settings and check it uses the same Wi-Fi name as this phone.",
        )
        FixerStep(
            number = 3,
            title = "TV settings",
            body = "LG: turn on \"LG Connect Apps\" (Settings → Network, or Settings → General → Mobile TV On).",
        )
        FixerStep(
            number = 4,
            title = "Type the TV's IP address",
            body = "Coming soon.",
        )

        TextButton(onClick = onClose) { Text("Back") }
    }
}

// One numbered step of the fixer.
@Composable
private fun FixerStep(number: Int, title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("$number. $title", style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
