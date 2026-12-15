package com.aheggy.tvremote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.ui.theme.TVRemoteTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Holding a key: wait this long, then repeat at this pace.
private const val REPEAT_START_MS = 400L
private const val REPEAT_EVERY_MS = 120L

// The whole remote. Buttons stay in fixed places so users always find them.
// The screen doesn't know which TV brand it talks to: it hands each key to onPress (the TV manager).
// enabled = false greys the buttons out while there is no connection.
// onType: sends text typed in the "Type" window to the TV.
@Composable
fun RemoteScreen(
    onPress: (RemoteKey) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onType: (String) -> Unit = {},
) {
    // A short, light vibration, the same one Android uses for on-screen keys. Needs no permission.
    val view = LocalView.current
    val press: (RemoteKey) -> Unit = { key ->
        if (enabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onPress(key)
        }
    }
    var typing by remember { mutableStateOf(false) }   // is the "Type on the TV" window open?

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top row: power on the left; mute and keyboard on the right.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundKey(
                "Power", enabled, onClick = { press(RemoteKey.POWER) },
                color = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundKey("Mute", enabled, onClick = { press(RemoteKey.MUTE) })
                RoundKey("Type", enabled, onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    typing = true
                })
            }
        }

        DPad(press, enabled)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillKey("Back", enabled) { press(RemoteKey.BACK) }
            PillKey("Home", enabled) { press(RemoteKey.HOME) }
            PillKey("Play/Pause", enabled) { press(RemoteKey.PLAY_PAUSE) }
        }

        VolumeRocker(press, enabled)
    }

    if (typing) {
        TypeDialog(
            onSend = { text -> onType(text); typing = false },
            onDismiss = { typing = false },
        )
    }
}

// The round arrow pad with a big OK in the middle. Arrows repeat while held.
@Composable
private fun DPad(press: (RemoteKey) -> Unit, enabled: Boolean) {
    Box(
        Modifier
            .size(250.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val arrow = Modifier.size(84.dp)
        HoldKey("▲", "Up", RemoteKey.UP, press, enabled, arrow.align(Alignment.TopCenter))
        HoldKey("◀", "Left", RemoteKey.LEFT, press, enabled, arrow.align(Alignment.CenterStart))
        HoldKey("▶", "Right", RemoteKey.RIGHT, press, enabled, arrow.align(Alignment.CenterEnd))
        HoldKey("▼", "Down", RemoteKey.DOWN, press, enabled, arrow.align(Alignment.BottomCenter))
        Button(
            onClick = { press(RemoteKey.OK) },
            enabled = enabled,
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(96.dp).align(Alignment.Center),
        ) {
            Text("OK", style = MaterialTheme.typography.titleLarge)
        }
    }
}

// "−  Volume  +" in one long pill. Both ends repeat while held.
@Composable
private fun VolumeRocker(press: (RemoteKey) -> Unit, enabled: Boolean) {
    val pill = RoundedCornerShape(50)
    Row(
        Modifier.clip(pill).background(MaterialTheme.colorScheme.surfaceVariant),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HoldKey("−", "Volume down", RemoteKey.VOLUME_DOWN, press, enabled, Modifier.size(width = 88.dp, height = 64.dp), pill)
        Text("Volume", style = MaterialTheme.typography.labelLarge, color = keyTextColor(enabled))
        HoldKey("+", "Volume up", RemoteKey.VOLUME_UP, press, enabled, Modifier.size(width = 88.dp, height = 64.dp), pill)
    }
}

// A key that sends once when touched, then keeps sending while the finger stays down.
@Composable
private fun HoldKey(
    label: String,
    description: String,          // what a screen reader (TalkBack) says
    key: RemoteKey,
    press: (RemoteKey) -> Unit,
    enabled: Boolean,
    modifier: Modifier,
    shape: Shape = CircleShape,
) {
    var pressed by remember { mutableStateOf(false) }
    // The gesture code below starts once; these always give it the newest values.
    val currentPress by rememberUpdatedState(press)
    val currentEnabled by rememberUpdatedState(enabled)

    Box(
        modifier
            .clip(shape)
            .background(if (pressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent)
            .pointerInput(key) {
                coroutineScope {
                    detectTapGestures(onPress = {
                        if (!currentEnabled) return@detectTapGestures
                        pressed = true
                        // Send now, wait a moment, then repeat until the finger lifts.
                        val repeater = launch {
                            currentPress(key)
                            delay(REPEAT_START_MS)
                            while (true) {
                                currentPress(key)
                                delay(REPEAT_EVERY_MS)
                            }
                        }
                        tryAwaitRelease()      // suspends until the finger lifts (or slides away)
                        repeater.cancel()
                        pressed = false
                    })
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick { currentPress(key); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.headlineSmall, color = keyTextColor(enabled))
    }
}

@Composable
private fun keyTextColor(enabled: Boolean): Color {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    return if (enabled) c else c.copy(alpha = 0.38f)   // greyed out when not connected
}

// A small round button (Power, Mute, Type).
@Composable
private fun RoundKey(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = contentColor),
        modifier = Modifier.size(64.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

// A wide rounded button (Back, Home, Play/Pause).
@Composable
private fun PillKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.size(width = 104.dp, height = 52.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

// The keyboard window: type here, and it appears in the text box open on the TV.
@Composable
private fun TypeDialog(onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type on the TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "First open a search or text box on the TV. Then type here and tap Send.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (text.isNotEmpty()) onSend(text) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSend(text) }, enabled = text.isNotEmpty()) { Text("Send") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// Lets Android Studio draw the screen in the Design view without running the app.
@Preview(showBackground = true)
@Composable
fun RemoteScreenPreview() {
    TVRemoteTheme {
        RemoteScreen(onPress = {}, enabled = true)
    }
}
