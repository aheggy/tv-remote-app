package com.aheggy.tvremote.ui

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.aheggy.tvremote.R
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.ui.theme.RemoteColors
import com.aheggy.tvremote.ui.theme.TVRemoteTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Holding a key: wait this long, then repeat at this pace.
private const val REPEAT_START_MS = 400L
private const val REPEAT_EVERY_MS = 120L

// How long Power must be held before it is sent.
private const val POWER_HOLD_MS = 500

// After a quick tap on Power, "HOLD" shows this long.
private const val HOLD_HINT_MS = 1500L

// Buttons look like this while there's no connection.
private const val DIMMED = 0.35f

// The smallest area a finger can tap. Buttons that look smaller still catch taps in this much space.
private val TAP_SIZE = 44.dp

// The small round buttons (Input, Back, Home, Mute, media, Settings, Keyboard) and their icons.
private val ROUND_KEY_SIZE = 52.dp
private val ROUND_ICON_SIZE = 26.dp

// The power button's outer size (red circle + ring). The Input button sits in a box this wide
// on the other side, so the TV name stays in the middle.
private val POWER_SIZE = 64.dp

// Width of the CH and VOL bars.
private val BAR_WIDTH = 56.dp

// Space between the rows under the D-pad.
private val GAP = 10.dp

// The CH and VOL bars are never shorter than Back, Home and Mute stacked with small gaps.
private val BAR_MIN_HEIGHT = ROUND_KEY_SIZE * 3 + 16.dp

// Everything under the D-pad needs at least this much height:
// gap + CH/VOL row + gap + media row + gap + color row (44 dp tap area).
private val BOTTOM_MIN_HEIGHT = GAP + BAR_MIN_HEIGHT + GAP + ROUND_KEY_SIZE + GAP + TAP_SIZE

// The D-pad never gets smaller than this, even on a short screen.
private val DPAD_MIN_SIZE = 180.dp

// The whole remote. Buttons stay in fixed places so users always find them.
// The screen doesn't know which TV brand it talks to: it hands each key to onPress (the TV manager).
// connected = false dims the buttons and makes them do nothing.
// onTvNameClick: tapping the TV name opens "Change TV". onType: text typed in the keyboard window.
@Composable
fun RemoteScreen(
    tvName: String,
    connected: Boolean,
    onPress: (RemoteKey) -> Unit,
    onTvNameClick: () -> Unit,
    modifier: Modifier = Modifier,
    onType: (String) -> Unit = {},
) {
    // A short, light vibration, the same one Android uses for on-screen keys. Needs no permission.
    val view = LocalView.current
    val vibrate = { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    val press: (RemoteKey) -> Unit = { key ->
        if (connected) {
            vibrate()
            onPress(key)
        }
    }
    // Is the "Type on the TV" window open? Nothing opens it for now (Keyboard has no action yet).
    var typing by remember { mutableStateOf(false) }

    // The remote fills the height AppScreen gives it (one phone screen).
    // BoxWithConstraints tells us that height (maxHeight) and the width (maxWidth), so we can size the D-pad
    // and keep it in the middle: the part above it and the part below it get the same height.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // D-pad: 70% of the width, but smaller if the screen is short, so the parts below still fit.
        val padSize = min(maxWidth * 0.7f, maxHeight - BOTTOM_MIN_HEIGHT * 2).coerceAtLeast(DPAD_MIN_SIZE)
        // Half of what's left goes under the D-pad (never less than the bottom part needs);
        // the rest goes above it. Equal halves = the OK circle sits in the middle of the screen.
        val bottomHeight = max(BOTTOM_MIN_HEIGHT, (maxHeight - padSize) / 2)

        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // ---- Above the D-pad: top row and app row, spread evenly over the space above it.
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                // 1. Top row: Input | TV name + status | Power
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(POWER_SIZE), contentAlignment = Alignment.CenterStart) {
                        IconKey(R.drawable.ic_input, "Input", connected, Modifier.alpha(dim(connected))) {
                            press(RemoteKey.INPUT)
                        }
                    }
                    TvNameAndStatus(
                        tvName, connected, onClick = onTvNameClick,
                        modifier = Modifier.weight(1f),            // takes all the space between the two buttons
                    )
                    PowerButton(
                        enabled = connected,
                        onPower = { press(RemoteKey.POWER) },
                        onTooShort = { vibrate() },         // the button shakes and shows "HOLD" by itself
                    )
                }

                // 2. App row: Settings | YouTube | Netflix | Keyboard
                // alpha = see-through-ness (1 = solid): dimmed when not connected.
                Row(
                    Modifier.fillMaxWidth().alpha(dim(connected)),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconKey(R.drawable.ic_settings, "Settings", connected) { press(RemoteKey.SETTINGS) }
                    AppButton("YouTube", R.drawable.ic_play_arrow, RemoteColors.Red, connected) { press(RemoteKey.YOUTUBE) }
                    AppButton("Netflix", R.drawable.ic_movie, Color.Black, connected) { press(RemoteKey.NETFLIX) }
                    // No action yet (Ahmed, 2026-12-16). To use the Type window again: `typing = true` here.
                    IconKey(R.drawable.ic_keyboard, "Keyboard", connected) { vibrate() }
                }
            }

            // ---- 3. D-pad, in the middle of the screen.
            DPad(press, connected, size = padSize, modifier = Modifier.alpha(dim(connected)))

            // ---- Below the D-pad: CH/VOL row (takes the spare height), media row, color row.
            Column(
                Modifier.height(bottomHeight).fillMaxWidth().padding(top = GAP).alpha(dim(connected)),
                verticalArrangement = Arrangement.spacedBy(GAP)
            ) {
                // 4. CH bar | Back, Home, Mute in one column | VOL bar. All as tall as the row.
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    RockerBar("CH", RemoteKey.CHANNEL_UP, RemoteKey.CHANNEL_DOWN,
                        R.drawable.ic_keyboard_arrow_up, R.drawable.ic_keyboard_arrow_down, press, connected)
                    // SpaceBetween: first button at the top, last at the bottom, the middle one halfway.
                    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        IconKey(R.drawable.ic_arrow_back, "Back", connected) { press(RemoteKey.BACK) }
                        IconKey(R.drawable.ic_home, "Home", connected) { press(RemoteKey.HOME) }
                        IconKey(R.drawable.ic_volume_off, "Mute", connected) { press(RemoteKey.MUTE) }
                    }
                    RockerBar("VOL", RemoteKey.VOLUME_UP, RemoteKey.VOLUME_DOWN,
                        R.drawable.ic_add, R.drawable.ic_remove, press, connected)
                }

                // 5. Media row
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconKey(R.drawable.ic_fast_rewind, "Rewind", connected) { press(RemoteKey.REWIND) }
                    IconKey(R.drawable.ic_play_pause, "Play or pause", connected) { press(RemoteKey.PLAY_PAUSE) }
                    IconKey(R.drawable.ic_stop, "Stop", connected) { press(RemoteKey.STOP) }
                    IconKey(R.drawable.ic_fast_forward, "Fast forward", connected) { press(RemoteKey.FAST_FORWARD) }
                }

                // 6. Color row
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColorKey("A", RemoteColors.Red, connected) { press(RemoteKey.RED) }
                    ColorKey("B", RemoteColors.Green, connected) { press(RemoteKey.GREEN) }
                    ColorKey("C", RemoteColors.Yellow, connected) { press(RemoteKey.YELLOW) }
                    ColorKey("D", RemoteColors.Blue, connected) { press(RemoteKey.BLUE) }
                }
            }
        }
    }

    if (typing) {
        TypeDialog(
            onSend = { text -> onType(text); typing = false },
            onDismiss = { typing = false },
        )
    }
}

private fun dim(connected: Boolean) = if (connected) 1f else DIMMED

// "LG TV" with a green or red dot and the word Connected / Disconnected under it. Tap = Change TV.
@Composable
private fun TvNameAndStatus(name: String, connected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick, onClickLabel = "Change TV")
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            name, color = RemoteColors.Icon, style = MaterialTheme.typography.titleMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,   // long names end with "…"
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dotColor = if (connected) RemoteColors.Connected else RemoteColors.Disconnected
            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(6.dp))
            Text(
                if (connected) "Connected" else "Disconnected",
                color = RemoteColors.Icon.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

// Red round Power button. It only sends after a 0.5 s hold, so a stray tap can't turn the TV off.
// While held, a red ring around it fills up like a clock hand.
// A quick tap sends nothing: the button shakes and shows "HOLD" for 1.5 s instead.
@Composable
private fun PowerButton(enabled: Boolean, onPower: () -> Unit, onTooShort: () -> Unit) {
    // Animatable: a number that can move smoothly from one value to another over time.
    // Here it is how full the ring is: 0 = empty, 1 = full.
    val ring = remember { Animatable(0f) }
    // The gesture code below starts once; these always give it the newest values.
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPower by rememberUpdatedState(onPower)
    val currentOnTooShort by rememberUpdatedState(onTooShort)

    // How far the button is pushed sideways right now, in dp (0 = in its place).
    val shake = remember { Animatable(0f) }
    // Counts quick taps. Each new tap starts the hint below again (and cancels the old one).
    var quickTaps by remember { mutableIntStateOf(0) }
    var showHold by remember { mutableStateOf(false) }   // "HOLD" instead of the icon?

    // LaunchedEffect: runs this code in the background when quickTaps changes.
    // If quickTaps changes again before it ends, the old run is stopped and a new one starts.
    LaunchedEffect(quickTaps) {
        if (quickTaps == 0) return@LaunchedEffect          // no tap yet (the screen just opened)
        showHold = true
        // keyframes: say exactly where the value should be at each moment: left, right, left... back to 0.
        launch {
            shake.animateTo(0f, keyframes {
                durationMillis = 300
                -8f at 40
                8f at 90
                -6f at 140
                6f at 190
                -3f at 240
            })
        }
        delay(HOLD_HINT_MS)
        showHold = false
    }
    val tooShort = {
        currentOnTooShort()          // the short vibration
        quickTaps++
    }

    Box(
        Modifier
            // offset: draw the button moved sideways by the shake amount (doesn't move other buttons).
            .offset { IntOffset(shake.value.dp.roundToPx(), 0) }
            .size(POWER_SIZE)
            .alpha(dim(enabled))
            // drawBehind: draw freely (lines, arcs) behind this box's content.
            .drawBehind {
                val stroke = 3.dp.toPx()
                drawArc(
                    color = RemoteColors.Power,
                    startAngle = -90f,                      // start at 12 o'clock
                    sweepAngle = 360f * ring.value,         // how much of the circle to draw
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke),
                )
            }
            .pointerInput(Unit) {
                coroutineScope {
                    detectTapGestures(onPress = {
                        if (!currentEnabled) return@detectTapGestures
                        // Fill the ring over 0.5 s. If it gets full, send Power.
                        val filling = launch {
                            ring.animateTo(1f, tween(POWER_HOLD_MS, easing = LinearEasing))
                            currentOnPower()
                        }
                        val lifted = tryAwaitRelease()      // true = finger lifted, false = slid away
                        if (!filling.isCompleted) {
                            filling.cancel()
                            if (lifted) tooShort()
                        }
                        ring.snapTo(0f)                     // empty the ring again
                    })
                }
            }
            // For screen readers (TalkBack): double-tap shows the hint, double-tap-and-hold turns off.
            .semantics {
                role = Role.Button
                contentDescription = "Power. Hold to turn off."
                onClick { tooShort(); true }
                onLongClick { currentOnPower(); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(ROUND_KEY_SIZE).clip(CircleShape).background(RemoteColors.Power),
            contentAlignment = Alignment.Center
        ) {
            if (showHold) {
                Text("HOLD", color = RemoteColors.Icon, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            } else {
                Icon(painterResource(R.drawable.ic_power_settings_new), null, tint = RemoteColors.Icon, modifier = Modifier.size(28.dp))
            }
        }
    }
}

// A button that LOOKS shorter than a finger (36 or 28 dp) but still catches taps over 44 dp of height.
// The outer box takes the tap; the inner, smaller box is what you see, and shows the press ripple.
// MutableInteractionSource: a little "news feed" of touches (pressed, released) that the outer box
// writes to and the inner box reads from, so the ripple appears on the inner box.
@Composable
private fun RowScope.ShortButton(
    visibleHeight: Dp,
    shape: Shape,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,   // what goes inside: icon, text...
) {
    val touches = remember { MutableInteractionSource() }
    Box(
        Modifier
            .weight(1f)                                   // share the row equally with the others
            .height(TAP_SIZE)
            .clickable(enabled = enabled, interactionSource = touches, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(visibleHeight)
                .clip(shape)
                .background(RemoteColors.Key)
                .indication(touches, ripple()),           // draw the press ripple here, not on the outer box
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

// A wide, short button that opens an app on the TV: a colored circle with an icon, then the app's name.
@Composable
private fun RowScope.AppButton(
    name: String,
    @DrawableRes icon: Int,
    circleColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    ShortButton(visibleHeight = 36.dp, shape = RoundedCornerShape(18.dp), enabled = enabled, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(circleColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(18.dp))
            }
            Text(name, color = RemoteColors.Icon, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

// One of the four color buttons: dark gray, a small white letter, and a thin colored line under it.
@Composable
private fun RowScope.ColorKey(letter: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    ShortButton(visibleHeight = 28.dp, shape = RoundedCornerShape(8.dp), enabled = enabled, onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(letter, color = RemoteColors.Icon, style = MaterialTheme.typography.labelMedium)
            Box(Modifier.width(16.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(color))
        }
    }
}

// The round arrow pad with OK in the middle. Arrows repeat while held.
// Everything inside grows with `size`: each arrow is a third of the pad, OK a bit more than a third.
@Composable
private fun DPad(press: (RemoteKey) -> Unit, enabled: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(RemoteColors.Key)
    ) {
        val arrow = Modifier.size(size * 0.32f)
        HoldKey(R.drawable.ic_keyboard_arrow_up, "Up", RemoteKey.UP, press, enabled, arrow.align(Alignment.TopCenter))
        HoldKey(R.drawable.ic_keyboard_arrow_left, "Left", RemoteKey.LEFT, press, enabled, arrow.align(Alignment.CenterStart))
        HoldKey(R.drawable.ic_keyboard_arrow_right, "Right", RemoteKey.RIGHT, press, enabled, arrow.align(Alignment.CenterEnd))
        HoldKey(R.drawable.ic_keyboard_arrow_down, "Down", RemoteKey.DOWN, press, enabled, arrow.align(Alignment.BottomCenter))
        Box(
            Modifier
                .size(size * 0.36f)
                .align(Alignment.Center)
                .clip(CircleShape)
                .background(RemoteColors.KeyLight)
                .clickable(enabled = enabled, onClickLabel = "OK") { press(RemoteKey.OK) },
            contentAlignment = Alignment.Center
        ) {
            Text("OK", color = RemoteColors.Icon, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

// A tall bar (as tall as its row): top key, label in the middle, bottom key. Used for CH and VOL. Both ends repeat while held.
@Composable
private fun RockerBar(
    label: String,
    upKey: RemoteKey,
    downKey: RemoteKey,
    @DrawableRes upIcon: Int,
    @DrawableRes downIcon: Int,
    press: (RemoteKey) -> Unit,
    enabled: Boolean,
) {
    val bar = RoundedCornerShape(BAR_WIDTH / 2)
    Column(
        Modifier.width(BAR_WIDTH).fillMaxHeight().clip(bar).background(RemoteColors.Key),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // weight(1f): each key takes half of what's left after the label.
        val half = Modifier.fillMaxWidth().weight(1f)
        HoldKey(upIcon, "$label up", upKey, press, enabled, half, bar)
        Text(label, color = RemoteColors.Icon.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
        HoldKey(downIcon, "$label down", downKey, press, enabled, half, bar)
    }
}

// A key that sends once when touched, then keeps sending while the finger stays down.
@Composable
private fun HoldKey(
    @DrawableRes icon: Int,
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
            .background(if (pressed) Color.White.copy(alpha = 0.12f) else Color.Transparent)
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
        Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(32.dp))
    }
}

// A small dark gray round button (52 dp) with a white icon.
@Composable
private fun IconKey(
    @DrawableRes icon: Int,
    description: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(ROUND_KEY_SIZE)
            .clip(CircleShape)
            .background(RemoteColors.Key)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(ROUND_ICON_SIZE))
    }
}

// The keyboard window: type here, and it appears in the text box open on the TV.
// Kept for when the Keyboard button gets its action back.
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
@Preview(showBackground = true, backgroundColor = 0xFF101012, widthDp = 400, heightDp = 860)
@Composable
fun RemoteScreenPreview() {
    TVRemoteTheme {
        Box(Modifier.fillMaxSize().background(RemoteColors.Background).padding(16.dp)) {
            RemoteScreen(tvName = "LG TV", connected = true, onPress = {}, onTvNameClick = {}, modifier = Modifier.fillMaxSize())
        }
    }
}
