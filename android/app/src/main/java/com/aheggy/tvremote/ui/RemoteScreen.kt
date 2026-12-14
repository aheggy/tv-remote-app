package com.aheggy.tvremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.ui.theme.TVRemoteTheme

// The whole remote. Buttons stay in fixed places so users always find them.
// The screen doesn't know which TV brand it talks to: it hands each key to onPress (the TV manager).
// enabled = false greys the buttons out while there is no connection.
@Composable
fun RemoteScreen(onPress: (RemoteKey) -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    // What every button does when tapped.
    val press: (RemoteKey) -> Unit = { key -> if (enabled) onPress(key) }

    // Column = stack things top to bottom.
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row = put things side by side.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Power", RemoteKey.POWER, press, enabled)
            RemoteButton("Mute", RemoteKey.MUTE, press, enabled)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Vol −", RemoteKey.VOLUME_DOWN, press, enabled)
            RemoteButton("Vol +", RemoteKey.VOLUME_UP, press, enabled)
        }

        Spacer(Modifier.height(16.dp))

        // The arrow pad: up, then left / OK / right, then down.
        RemoteButton("▲", RemoteKey.UP, press, enabled)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RemoteButton("◀", RemoteKey.LEFT, press, enabled)
            RemoteButton("OK", RemoteKey.OK, press, enabled)
            RemoteButton("▶", RemoteKey.RIGHT, press, enabled)
        }
        RemoteButton("▼", RemoteKey.DOWN, press, enabled)

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Back", RemoteKey.BACK, press, enabled)
            RemoteButton("Home", RemoteKey.HOME, press, enabled)
            RemoteButton("Play/Pause", RemoteKey.PLAY_PAUSE, press, enabled)
        }
    }
}

// One remote button. A tap calls onPress with this button's key.
@Composable
fun RemoteButton(label: String, key: RemoteKey, onPress: (RemoteKey) -> Unit, enabled: Boolean = true) {
    Button(
        onClick = { onPress(key) },
        enabled = enabled,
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
        RemoteScreen(onPress = {}, enabled = true)
    }
}
