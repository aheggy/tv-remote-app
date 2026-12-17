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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.aheggy.tvremote.R
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.ui.theme.RemoteColors
import com.aheggy.tvremote.ui.theme.TVRemoteTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

// ---------- Timing ----------

// Holding a key: wait this long, then repeat at this pace.
private const val REPEAT_START_MS = 400L
private const val REPEAT_EVERY_MS = 120L

// How long Power must be held before it is sent.
private const val POWER_HOLD_MS = 500

// After a quick tap on Power, "HOLD" shows this long.
private const val HOLD_HINT_MS = 1500L

// ---------- One look for the whole screen (Final design v2) ----------
// Everything is always at full brightness: no dimming, also when no TV is connected.

// Every icon is this size; the D-pad arrows are a bit bigger.
private val ICON_SIZE = 26.dp
private val ARROW_ICON_SIZE = 28.dp

// TextStyle: font size, weight, etc. in one object. Every word on a button uses this one style:
// OK, CH, VOL, YouTube, Netflix, A to D and the TV name.
private val LABEL = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = RemoteColors.Icon)

// The status line under the TV name: the only gray text on the remote.
private val STATUS = TextStyle(fontSize = 13.sp, color = RemoteColors.StatusText)

// Small round buttons (Input, Settings, Keyboard, media, A to D): this share of the screen width,
// kept between 44 dp (a finger) and 64 dp.
private const val KEY_SHARE_OF_WIDTH = 0.147f       // 379 dp wide (normal phone) → 56 dp
private val KEY_MIN = 44.dp
private val KEY_MAX = 64.dp

// Back, Home and Mute (between CH and VOL) are this much bigger than the other round keys, up to 64 dp.
private val BIG_KEY_EXTRA = 8.dp
private val BIG_KEY_MAX = 64.dp

// Space around the round Power button for its red "hold" ring.
private val POWER_RING_SPACE = 12.dp

// CH and VOL bars.
private val BAR_WIDTH = 64.dp

// Gap between the buttons of the app row.
private val SMALL_GAP = 8.dp

// Inside the YouTube / Netflix pills: side padding, the colored circle, the icon in it, the gap before the name.
// The name is 15 sp, and shrinks by itself (down to 12 sp) on narrow pills so it never runs past the edge.
private val PILL_PADDING = 12.dp
private val PILL_CIRCLE = 24.dp
private val PILL_ICON = 16.dp            // smaller than other icons so it fits inside the 24 dp circle
private val PILL_SPACING = 6.dp
private val PILL_TEXT = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = RemoteColors.Icon)

// D-pad: share of the width, gap between arrows, dark ring around OK, size of OK.
private const val DPAD_SHARE_OF_WIDTH = 0.75f
private val DPAD_ARROW_GAP = 6.dp
private val DPAD_RING_GAP = 12.dp
private const val OK_SHARE_OF_DPAD = 0.36f
// On a short screen the D-pad may shrink, but we first try to keep it at least this big.
private const val DPAD_GOOD_SHARE_OF_WIDTH = 0.45f
private val DPAD_MIN = 120.dp

// The gap between rows: the same everywhere. 16 dp, or less on short screens (we try these in order).
private val ROW_GAP_STEPS = listOf(16.dp, 12.dp, 8.dp)
private const val ROW_GAPS = 5          // 6 rows → 5 gaps between them

// The remote never scrolls. On a very short screen the round keys may get this small, so nothing is cut off.
private val KEY_SMALLEST = 36.dp

// ---------- Sizes worked out from the real screen ----------

// All the sizes that depend on the screen, in one place.
private class RemoteSizes(
    val key: Dp,           // small round buttons
    val bigKey: Dp,        // Back, Home, Mute
    val gap: Dp,           // gap between rows
    val bar: Dp,           // height of the CH and VOL bars (and of their row)
    val dpad: Dp,          // the whole D-pad
    val fits: Boolean,     // does it all fit, with the D-pad still a good size?
)

// Works out the sizes for a remote `width` wide and `height` tall.
// First try the nicest sizes. If they don't fit, give up space in this order:
// smaller row gaps, then Back/Home/Mute as big as the other keys, then all keys 2 dp smaller, and again.
private fun remoteSizes(width: Dp, height: Dp): RemoteSizes {
    val dpadGood = max(DPAD_MIN, width * DPAD_GOOD_SHARE_OF_WIDTH)
    var key = (width * KEY_SHARE_OF_WIDTH).coerceIn(KEY_MIN, KEY_MAX)
    while (true) {
        for (gap in ROW_GAP_STEPS) {
            for (extra in listOf(BIG_KEY_EXTRA, 0.dp)) {
                val bigKey = (key + extra).coerceAtMost(max(key, BIG_KEY_MAX))
                val sizes = sizesFor(key, bigKey, gap, width, height, dpadGood)
                if (sizes.fits) return sizes
            }
        }
        // Even the smallest keys don't fit: use them anyway (only on very short screens).
        if (key <= KEY_SMALLEST) return sizesFor(key, key, ROW_GAP_STEPS.last(), width, height, dpadGood)
        key -= 2.dp
    }
}

// The sizes for one choice of key size, middle-key size and row gap.
private fun sizesFor(key: Dp, bigKey: Dp, gap: Dp, width: Dp, height: Dp, dpadGood: Dp): RemoteSizes {
    // Rows with a fixed height: top row (Power with its ring), app row, media row, color row, plus the gaps.
    val fixed = (key + POWER_RING_SPACE) + key * 3 + gap * ROW_GAPS
    // The bars hold Back, Home and Mute next to them (at least 8 dp apart); taller than 24 dp apart looks stretched.
    val barMin = bigKey * 3 + 8.dp * 2
    val barMax = bigKey * 3 + 24.dp * 2

    // The D-pad wants 75% of the width. The bars get the height that is left (between barMin and barMax).
    val wantedDpad = width * DPAD_SHARE_OF_WIDTH
    val leftForBars = height - fixed - wantedDpad
    val bar = leftForBars.coerceIn(barMin, barMax)
    // Short screen: if the bars would be too short, the D-pad gives up that height.
    val dpad = if (leftForBars >= barMin) wantedDpad else wantedDpad - (barMin - leftForBars)
    return RemoteSizes(
        key, bigKey, gap, bar,
        dpad = dpad.coerceAtLeast(DPAD_MIN),
        fits = dpad >= dpadGood,
    )
}

// ---------- The screen ----------

// What the middle of the top row shows: a title (the TV's name, or "Searching for TVs..."),
// an optional second line ("Connected"), and the little sign before it.
data class TopStatus(val title: String, val detail: String?, val sign: StatusSign)

// GREEN / RED: a colored dot. BUSY: a small spinning circle (searching, connecting).
enum class StatusSign { GREEN, RED, BUSY }

// The whole remote, exactly one screen tall: it never scrolls. Buttons stay in fixed places so users always find them.
// The screen doesn't know which TV brand it talks to: it hands each key to onPress (the TV manager).
// connected = false: buttons look the same, but tapping one opens the TV list (onStatusClick) instead.
// onStatusClick: tapping the status in the top row opens the TV list. onType: text typed in the keyboard window.
@Composable
fun RemoteScreen(
    status: TopStatus,
    connected: Boolean,
    onPress: (RemoteKey) -> Unit,
    onStatusClick: () -> Unit,
    modifier: Modifier = Modifier,
    onType: (String) -> Unit = {},
) {
    // A short, light vibration, the same one Android uses for on-screen keys. Needs no permission.
    val view = LocalView.current
    val vibrate = { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    val press: (RemoteKey) -> Unit = { key ->
        vibrate()
        if (connected) onPress(key)
        else onStatusClick()          // no TV yet: show the TV list instead of doing nothing
    }
    // Is the "Type on the TV" window open? Nothing opens it for now (Keyboard has no action yet).
    var typing by remember { mutableStateOf(false) }

    // BoxWithConstraints: a Box that tells its content how much room it really has (maxWidth, maxHeight).
    // We size everything from that, so the remote fits small and large phones alike.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val sizes = remoteSizes(maxWidth, maxHeight)
        val key = sizes.key

        // spacedBy(gap): the same gap between every two rows.
        // The D-pad's row has weight(1f), so it takes all the height left over: no empty space at the bottom.
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(sizes.gap)
        ) {
            // 1. Top row: Input | TV name + status | Power
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // As wide as the Power button, so the TV name sits exactly in the middle.
                Box(Modifier.width(key + POWER_RING_SPACE), contentAlignment = Alignment.CenterStart) {
                    IconKey(R.drawable.ic_input, "Input", key) { press(RemoteKey.INPUT) }
                }
                StatusArea(
                    status, onClick = onStatusClick,
                    modifier = Modifier.weight(1f),            // takes all the space between the two buttons
                )
                PowerButton(
                    keySize = key,
                    onPower = { press(RemoteKey.POWER) },
                    onTooShort = { vibrate() },                // the button shakes and shows "HOLD" by itself
                )
            }

            // 2. App row: Settings | YouTube | Netflix | Keyboard, all as tall as a round key.
            Row(
                Modifier.fillMaxWidth().height(key),
                horizontalArrangement = Arrangement.spacedBy(SMALL_GAP),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconKey(R.drawable.ic_settings, "Settings", key) { press(RemoteKey.SETTINGS) }
                AppButton("YouTube", R.drawable.ic_play_arrow, RemoteColors.Red) { press(RemoteKey.YOUTUBE) }
                AppButton("Netflix", R.drawable.ic_movie, Color.Black) { press(RemoteKey.NETFLIX) }
                // No action yet (Ahmed, 2026-12-16). To use the Type window again: `typing = true` here.
                IconKey(R.drawable.ic_keyboard, "Keyboard", key) { vibrate() }
            }

            // 3. CH bar | Back, Home, Mute | VOL bar. The middle buttons spread over the bars' full height:
            // SpaceBetween puts Back level with the top of the bars, Mute with the bottom, Home in the middle.
            Row(
                Modifier.fillMaxWidth().height(sizes.bar),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RockerBar("CH", RemoteKey.CHANNEL_UP, RemoteKey.CHANNEL_DOWN,
                    R.drawable.ic_keyboard_arrow_up, R.drawable.ic_keyboard_arrow_down, press, connected)
                Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    IconKey(R.drawable.ic_arrow_back, "Back", sizes.bigKey) { press(RemoteKey.BACK) }
                    IconKey(R.drawable.ic_home, "Home", sizes.bigKey) { press(RemoteKey.HOME) }
                    IconKey(R.drawable.ic_volume_off, "Mute", sizes.bigKey) { press(RemoteKey.MUTE) }
                }
                RockerBar("VOL", RemoteKey.VOLUME_UP, RemoteKey.VOLUME_DOWN,
                    R.drawable.ic_add, R.drawable.ic_remove, press, connected)
            }

            // 4. D-pad, centered in all the height that is left.
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                DPad(press, connected, size = sizes.dpad)
            }

            // 5. Media row. SpaceEvenly + same-size buttons = four even columns.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconKey(R.drawable.ic_fast_rewind, "Rewind", key) { press(RemoteKey.REWIND) }
                IconKey(R.drawable.ic_play_pause, "Play or pause", key) { press(RemoteKey.PLAY_PAUSE) }
                IconKey(R.drawable.ic_stop, "Stop", key) { press(RemoteKey.STOP) }
                IconKey(R.drawable.ic_fast_forward, "Fast forward", key) { press(RemoteKey.FAST_FORWARD) }
            }

            // 6. Color row: same row setup and same button size, so it lines up under the media row.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ColorKey("A", RemoteColors.Red, key) { press(RemoteKey.RED) }
                ColorKey("B", RemoteColors.Green, key) { press(RemoteKey.GREEN) }
                ColorKey("C", RemoteColors.Yellow, key) { press(RemoteKey.YELLOW) }
                ColorKey("D", RemoteColors.Blue, key) { press(RemoteKey.BLUE) }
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

// ---------- Top row ----------

// The middle of the top row. Two lines ("LG 55UQ7570PUJ" over "● Connected"), or one line when there's
// no second line ("◌ Searching for TVs..."). Tapping it opens the TV list.
@Composable
private fun StatusArea(status: TopStatus, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick, onClickLabel = "Choose a TV")
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (status.detail == null) {
            // One line: the sign right before the title.
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusSignView(status.sign)
                Spacer(Modifier.width(6.dp))
                Text(status.title, style = LABEL, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(status.title, style = LABEL, maxLines = 1, overflow = TextOverflow.Ellipsis)  // long names end with "…"
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusSignView(status.sign)
                Spacer(Modifier.width(6.dp))
                Text(status.detail, style = STATUS, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// The little sign before the status: a green or red dot, or a small spinning circle.
@Composable
private fun StatusSignView(sign: StatusSign) {
    when (sign) {
        StatusSign.GREEN -> Box(Modifier.size(8.dp).clip(CircleShape).background(RemoteColors.Connected))
        StatusSign.RED -> Box(Modifier.size(8.dp).clip(CircleShape).background(RemoteColors.Disconnected))
        // CircularProgressIndicator with no progress value spins until it is removed.
        StatusSign.BUSY -> CircularProgressIndicator(
            Modifier.size(12.dp), color = RemoteColors.Icon, strokeWidth = 2.dp,
        )
    }
}

// Solid red round Power button. It only sends after a 0.5 s hold, so a stray tap can't turn the TV off.
// While held, a red ring around it fills up like a clock hand.
// A quick tap sends nothing: the button shakes and shows "HOLD" for 1.5 s instead.
@Composable
private fun PowerButton(keySize: Dp, onPower: () -> Unit, onTooShort: () -> Unit) {
    // Animatable: a number that can move smoothly from one value to another over time.
    // Here it is how full the ring is: 0 = empty, 1 = full.
    val ring = remember { Animatable(0f) }
    // The gesture code below starts once; these always give it the newest values.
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
            .size(keySize + POWER_RING_SPACE)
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
            Modifier.size(keySize).clip(CircleShape).background(RemoteColors.Power),
            contentAlignment = Alignment.Center
        ) {
            if (showHold) {
                Text("HOLD", color = RemoteColors.Icon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(painterResource(R.drawable.ic_power_settings_new), null, tint = RemoteColors.Icon, modifier = Modifier.size(ICON_SIZE))
            }
        }
    }
}

// ---------- Buttons ----------

// The base of every round button: dark gray circle, `size` wide, with something in the middle.
// content: @Composable () -> Unit means "a piece of screen the caller passes in" (an icon, a letter...).
@Composable
private fun RoundKey(
    description: String,       // what a screen reader (TalkBack) says
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(RemoteColors.Key)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// A round button with a white icon.
@Composable
private fun IconKey(
    @DrawableRes icon: Int,
    description: String,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    RoundKey(description, size, modifier, onClick) {
        Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(ICON_SIZE))
    }
}

// One of the four color buttons: round and dark gray like the others, a letter with a short colored line under it.
@Composable
private fun ColorKey(letter: String, color: Color, size: Dp, onClick: () -> Unit) {
    RoundKey("Button $letter", size, onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(letter, style = LABEL)
            Box(Modifier.width(16.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(color))
        }
    }
}

// A wide pill button that opens an app on the TV: a small colored circle with an icon, then the app's name.
// The circle and the name sit together in the middle of the pill.
// RowScope: this button lives inside a Row, so it may use weight() to share the row's width.
@Composable
private fun RowScope.AppButton(
    name: String,
    @DrawableRes icon: Int,
    circleColor: Color,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .weight(1f)                          // YouTube and Netflix share the middle equally
            .fillMaxHeight()                     // as tall as the row (one round key)
            .clip(CircleShape)                   // a circle shape on a wide box gives fully round ends: a pill
            .background(RemoteColors.Key)
            .clickable(onClick = onClick)
            .padding(horizontal = PILL_PADDING),
        horizontalArrangement = Arrangement.spacedBy(PILL_SPACING, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(PILL_CIRCLE).clip(CircleShape).background(circleColor), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(PILL_ICON))
        }
        // weight(1f, fill = false): the name may use the rest of the pill, but no more.
        // autoSize: starts at 15 sp and steps down (to 12 sp at the smallest) until the whole word fits on one line.
        BasicText(
            name,
            modifier = Modifier.weight(1f, fill = false),
            style = PILL_TEXT,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
        )
    }
}

// A tall rounded bar: top key, label in the middle, bottom key. Used for CH and VOL. Both ends repeat while held.
@Composable
private fun RockerBar(
    label: String,
    upKey: RemoteKey,
    downKey: RemoteKey,
    @DrawableRes upIcon: Int,
    @DrawableRes downIcon: Int,
    press: (RemoteKey) -> Unit,
    repeats: Boolean,
) {
    val bar = RoundedCornerShape(BAR_WIDTH / 2)
    Column(
        Modifier.width(BAR_WIDTH).fillMaxHeight().clip(bar).background(RemoteColors.Key),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // weight(1f): each key takes half of what's left after the label.
        val half = Modifier.fillMaxWidth().weight(1f)
        HoldKey(upIcon, "$label up", upKey, press, repeats, half, bar)
        Text(label, style = LABEL)
        HoldKey(downIcon, "$label down", downKey, press, repeats, half, bar)
    }
}

// ---------- D-pad ----------

// The round D-pad: four separate arrow buttons in a ring, a dark gap ring, and the round OK in the middle.
@Composable
private fun DPad(press: (RemoteKey) -> Unit, repeats: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val okSize = size * OK_SHARE_OF_DPAD
    // The arrows start this far from the middle; between them and OK is the dark gap ring.
    val innerRadius = okSize / 2 + DPAD_RING_GAP
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        ArrowKey(0, R.drawable.ic_keyboard_arrow_up, "Up", RemoteKey.UP, size, innerRadius, press, repeats)
        ArrowKey(1, R.drawable.ic_keyboard_arrow_right, "Right", RemoteKey.RIGHT, size, innerRadius, press, repeats)
        ArrowKey(2, R.drawable.ic_keyboard_arrow_down, "Down", RemoteKey.DOWN, size, innerRadius, press, repeats)
        ArrowKey(3, R.drawable.ic_keyboard_arrow_left, "Left", RemoteKey.LEFT, size, innerRadius, press, repeats)
        // OK: a lighter circle. contentAlignment = Center + TextAlign.Center put "OK" exactly in the middle.
        Box(
            Modifier
                .size(okSize)
                .clip(CircleShape)
                .background(RemoteColors.KeyLight)
                .clickable(onClickLabel = "OK") { press(RemoteKey.OK) },
            contentAlignment = Alignment.Center
        ) {
            Text("OK", style = LABEL, textAlign = TextAlign.Center)
        }
    }
}

// One arrow of the D-pad. `turns` = how many quarter turns clockwise from Up: 0 Up, 1 Right, 2 Down, 3 Left.
// It covers the whole D-pad box, but its shape (ArrowShape) cuts it down to one quarter of the ring,
// and taps outside that shape go through to the other arrows.
@Composable
private fun ArrowKey(
    turns: Int,
    @DrawableRes icon: Int,
    description: String,
    key: RemoteKey,
    dpadSize: Dp,
    innerRadius: Dp,
    press: (RemoteKey) -> Unit,
    repeats: Boolean,
) {
    val shape = remember(turns, innerRadius) { ArrowShape(turns, innerRadius, DPAD_ARROW_GAP) }
    // Put the icon in the middle of the arrow's band: halfway between the inner and outer edge.
    val iconDistance = (innerRadius + dpadSize / 2) / 2
    val (dx, dy) = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)[turns]   // which way: up, right, down, left
    HoldKey(
        icon, description, key, press, repeats,
        modifier = Modifier.fillMaxSize(),
        shape = shape,
        color = RemoteColors.Key,
        iconSize = ARROW_ICON_SIZE,
        iconModifier = Modifier.offset(x = iconDistance * dx, y = iconDistance * dy),
    )
}

// The shape of one D-pad arrow: a quarter of a thick ring, with straight cut ends so there is a
// `gap` between neighbors. Shape: tells Compose the outline of a box; clip() uses it both to draw
// and to decide which taps land on the box.
private class ArrowShape(private val turns: Int, private val innerRadius: Dp, private val gap: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val center = size.center
        val outer = size.minDimension / 2
        val inner = with(density) { innerRadius.toPx() }
        // A point given as (sideways, up) from the center, turned `turns` quarter turns clockwise, on the screen.
        fun point(side: Float, up: Float): Offset {
            var p = Offset(side, -up)                     // on screen, y grows downward
            repeat(turns) { p = Offset(-p.y, p.x) }       // one quarter turn clockwise
            return center + p
        }
        // The ring: the big circle with the small circle cut out.
        val ring = Path.combine(
            PathOperation.Difference,
            Path().apply { addOval(Rect(center, outer)) },
            Path().apply { addOval(Rect(center, inner)) },
        )
        // A wedge pointing at the center, sides at 45°. Moving it out by `lift` leaves gap/2 on each side.
        val lift = with(density) { gap.toPx() } / sqrt(2f)
        val far = size.maxDimension
        val wedge = Path().apply {
            point(0f, lift).let { moveTo(it.x, it.y) }
            point(-far, lift + far).let { lineTo(it.x, it.y) }
            point(far, lift + far).let { lineTo(it.x, it.y) }
            close()
        }
        // Keep only the part of the ring that is inside the wedge.
        return Outline.Generic(Path.combine(PathOperation.Intersect, ring, wedge))
    }
}

// A key that sends once when touched, then keeps sending while the finger stays down.
// Used for the D-pad arrows and the CH / VOL ends.
// repeats = false (no TV connected): send once only; the press then just opens the TV list.
@Composable
private fun HoldKey(
    @DrawableRes icon: Int,
    description: String,          // what a screen reader (TalkBack) says
    key: RemoteKey,
    press: (RemoteKey) -> Unit,
    repeats: Boolean,
    modifier: Modifier,
    shape: Shape = CircleShape,
    color: Color = Color.Transparent,         // the key's own color (the bars draw theirs behind it)
    iconSize: Dp = ICON_SIZE,
    iconModifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    // The gesture code below starts once; these always give it the newest values.
    val currentPress by rememberUpdatedState(press)
    val currentRepeats by rememberUpdatedState(repeats)

    Box(
        modifier
            .clip(shape)                                 // also limits taps to the shape
            .background(color)
            .background(if (pressed) Color.White.copy(alpha = 0.12f) else Color.Transparent)  // press feedback
            .pointerInput(key) {
                coroutineScope {
                    detectTapGestures(onPress = {
                        pressed = true
                        // Send now, wait a moment, then repeat until the finger lifts.
                        val repeater = launch {
                            currentPress(key)
                            if (!currentRepeats) return@launch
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
        Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = iconModifier.size(iconSize))
    }
}

// ---------- Keyboard window ----------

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

// ---------- Previews ----------

// Lets Android Studio draw the screen in the Design view without running the app.
// Each @Preview is one phone size; Android Studio shows them side by side.
// The padding copies the real app: 24 dp status bar on top, 48 dp gesture/button bar at the bottom,
// and the app's own 16 dp edge. So if it fits here, it fits on a real phone of that size.
@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    TVRemoteTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(RemoteColors.Background)
                .padding(start = 16.dp, end = 16.dp, top = 24.dp + 16.dp, bottom = 48.dp + 16.dp)
        ) {
            content()
        }
    }
}

@Preview(name = "Small phone", showBackground = true, backgroundColor = 0xFF121214, widthDp = 360, heightDp = 640)
@Preview(name = "Normal phone", showBackground = true, backgroundColor = 0xFF121214, widthDp = 411, heightDp = 891)
@Preview(name = "Large phone", showBackground = true, backgroundColor = 0xFF121214, widthDp = 480, heightDp = 1000)
@Composable
fun RemoteScreenPreview() {
    PreviewFrame {
        RemoteScreen(
            status = TopStatus("LG 55UQ7570PUJ", "Connected", StatusSign.GREEN),
            connected = true, onPress = {}, onStatusClick = {},
        )
    }
}

// The top row while the app looks for TVs. Buttons look exactly the same (no dimming).
@Preview(name = "Searching (small phone)", showBackground = true, backgroundColor = 0xFF121214, widthDp = 360, heightDp = 640)
@Composable
fun RemoteScreenSearchingPreview() {
    PreviewFrame {
        RemoteScreen(
            status = TopStatus("Searching for TVs...", null, StatusSign.BUSY),
            connected = false, onPress = {}, onStatusClick = {},
        )
    }
}

// The top row while the TV shows its "Accept" prompt.
@Preview(name = "Pairing (normal phone)", showBackground = true, backgroundColor = 0xFF121214, widthDp = 411, heightDp = 891)
@Composable
fun RemoteScreenPairingPreview() {
    PreviewFrame {
        RemoteScreen(
            status = TopStatus("LG 55UQ7570PUJ", "Press Accept on the TV", StatusSign.BUSY),
            connected = false, onPress = {}, onStatusClick = {},
        )
    }
}
