package com.aheggy.tvremote.ui

import android.util.Log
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aheggy.tvremote.ui.theme.TVRemoteTheme

// Tag for our log lines, so we can filter them in Logcat.
private const val TAG = "Remote"

// The whole remote. Buttons stay in fixed places so users always find them.
@Composable
fun RemoteScreen(modifier: Modifier = Modifier) {
    // Column = stack things top to bottom.
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row = put things side by side.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Power", "POWER")
            RemoteButton("Mute", "MUTE")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Vol −", "VOLUME_DOWN")
            RemoteButton("Vol +", "VOLUME_UP")
        }

        Spacer(Modifier.height(16.dp))

        // The arrow pad: up, then left / OK / right, then down.
        RemoteButton("▲", "UP")
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RemoteButton("◀", "LEFT")
            RemoteButton("OK", "OK")
            RemoteButton("▶", "RIGHT")
        }
        RemoteButton("▼", "DOWN")

        Spacer(Modifier.height(16.dp))

        // TODO(Ahmed): add a Row here with three buttons: Back, Home, Play/Pause.
        // Key names: "BACK", "HOME", "PLAY_PAUSE". Copy the shape of the Power/Mute row.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RemoteButton("Back", "BACK")
            RemoteButton("Home", "HOME")
            RemoteButton("Play/Pause", "PLAY_PAUSE")
        }
    }
}

// One remote button. For now a tap only logs the key name.
// Later it will send the key to the TV.
@Composable
fun RemoteButton(label: String, key: String) {
    Button(
        onClick = { Log.d(TAG, "Pressed $key") },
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
        RemoteScreen()
    }
}
