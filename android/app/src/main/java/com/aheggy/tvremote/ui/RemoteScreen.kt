package com.aheggy.tvremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aheggy.tvremote.tv.FakeDriver
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.tv.TvDriver
import com.aheggy.tvremote.ui.theme.TVRemoteTheme
import kotlinx.coroutines.launch

// The whole remote. Buttons stay in fixed places so users always find them.
// The screen doesn't know which TV brand it talks to: it only uses TvDriver.
@Composable
fun RemoteScreen(driver: TvDriver, modifier: Modifier = Modifier) {
    // A scope tied to this screen, for running suspend functions from a tap.
    val scope = rememberCoroutineScope()
    // What every button does when tapped: hand its key to the driver.
    val press: (RemoteKey) -> Unit = { key ->
        scope.launch { driver.sendKey(key) }
    }

    // Column = stack things top to bottom.
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row = put things side by side.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Power", RemoteKey.POWER, press)
            RemoteButton("Mute", RemoteKey.MUTE, press)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Vol −", RemoteKey.VOLUME_DOWN, press)
            RemoteButton("Vol +", RemoteKey.VOLUME_UP, press)
        }

        Spacer(Modifier.height(16.dp))

        // The arrow pad: up, then left / OK / right, then down.
        RemoteButton("▲", RemoteKey.UP, press)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RemoteButton("◀", RemoteKey.LEFT, press)
            RemoteButton("OK", RemoteKey.OK, press)
            RemoteButton("▶", RemoteKey.RIGHT, press)
        }
        RemoteButton("▼", RemoteKey.DOWN, press)

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Back", RemoteKey.BACK, press)
            RemoteButton("Home", RemoteKey.HOME, press)
            RemoteButton("Play/Pause", RemoteKey.PLAY_PAUSE, press)
        }
    }
}

// One remote button. A tap calls onPress with this button's key.
@Composable
fun RemoteButton(label: String, key: RemoteKey, onPress: (RemoteKey) -> Unit) {
    Button(
        onClick = { onPress(key) },
        modifier = Modifier.size(width = 96.dp, height = 56.dp)
    ) {
        Text(label)
    }
}

// Lets Android Studio draw the screen in the Design view without running the app.
@Preview(showBackground = true)
@Composable
fun RemoteScreenPreview() {
    TVRemoteTheme {
        RemoteScreen(driver = FakeDriver())
    }
}
