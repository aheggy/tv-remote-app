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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.aheggy.tvremote.R
import com.aheggy.tvremote.tv.RemoteKey
import com.aheggy.tvremote.ui.theme.RemoteColors
import com.aheggy.tvremote.ui.theme.TVRemoteTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

// ---------- Timing ----------

// Holding a key: wait this long, then repeat at this pace.
private const val REPEAT_START_MS = 400L
private const val REPEAT_EVERY_MS = 120L

// How long Power must be held before it is sent.
private const val POWER_HOLD_MS = 500

// After a quick tap on Power, "HOLD" shows this long.
private const val HOLD_HINT_MS = 1500L

// ---------- Sizes: one reference phone, one scale factor ----------
// The design is FINAL (Ahmed, 2026-12-17). It was made on a phone about 411 dp wide (1080 x 2340 px).
// Every size below is how big it is on that phone. On any other phone, every size is multiplied by the
// same number (the scale), so the remote looks exactly the same, just bigger or smaller.

// The reference phone's remote area: the whole safe area (status bar and gesture bar left out), side padding included.
// 411 x 891 dp screen, minus a 24 dp status bar and a 48 dp gesture bar = 411 x 819.
private const val REFERENCE_WIDTH = 411f
private const val REFERENCE_HEIGHT = 819f

// The scale never goes below / above these.
private const val SCALE_MIN = 0.75f
private const val SCALE_MAX = 1.3f

// On tablets the remote stops growing at this width and sits in the middle.
private val MAX_REMOTE_WIDTH = 480.dp

// A finger needs at least this much: keys never get smaller than 44 dp tall.
private val MIN_TAP = 44.dp

// The flexible gaps between sections are never smaller than this. If a screen is too short for that,
// the D-pad and the CH/VOL block give up some height instead.
private val MIN_GAP = 8.dp

// Gap() goes between the six sections and below the last one: 6 gaps that share the height left over.
private const val GAPS = 6

// The D-pad is 1.5 times wider than tall, and OK is the same share of it everywhere.
private const val DPAD_RATIO = 1.5f
private const val OK_SHARE_OF_DPAD_WIDTH = 110f / 379f
private const val OK_RATIO = 110f / 70f

// Every size of the remote, in one place. `reference` holds the sizes on the reference phone;
// `scaledBy` makes the sizes for any other phone.
// data class: a class that just holds values; copy() makes a changed copy.
data class RemoteDimens(
    val sidePadding: Dp,        // space at the left and right edge (and above the top row)
    val key: Dp,               // small square buttons (Input, Power, Settings, Keyboard), and the app row's height
    val ringSpace: Dp,          // room around Power for its red "hold" ring
    val ringStroke: Dp,         // thickness of that ring
    val smallGap: Dp,           // gap between buttons in a row
    val keyCorner: Dp,          // rounded-square corners
    val pillCorner: Dp,         // YouTube / Netflix pill corners
    val pillPadding: Dp,        // space inside a pill, left and right
    val pillPaddingTight: Dp,   // ...on a pill too narrow for the name
    val pillSpacing: Dp,        // gap between a pill's icon and name
    val pillSpacingTight: Dp,
    val barWidth: Dp,           // CH and VOL bars
    val blockHeight: Dp,        // the CH / VOL bars, and Back + Home + Mute together
    val middleGap: Dp,          // gap between Back, Home and Mute
    val dpadWidth: Dp,          // the D-pad (its height is width / 1.5)
    val dpadCorner: Dp,
    val arrowGap: Dp,           // dark gap between two D-pad arrows
    val ringGap: Dp,            // dark ring around OK
    val okCorner: Dp,
    val bottomKeyHeight: Dp,    // media keys and A-D keys (their width comes from the row: 4 equal shares)
    val statusCorner: Dp,       // the tap area around the TV name
    val statusPadding: Dp,
    val signGap: Dp,            // gap after the status dot
    val statusDot: Dp,
    val spinner: Dp,
    val spinnerStroke: Dp,
    val colorLineWidth: Dp,     // the colored line under A-D
    val colorLineHeight: Dp,
    val shake: Dp,              // how far Power moves when it shakes
    val icon: Dp,               // every icon...
    val arrowIcon: Dp,          // ...except the D-pad arrows,
    val pillIcon: Dp,           // the pill icons
    val chevron: Dp,            // and the ">" after the TV name
    val label: TextUnit,        // TV name, A-D
    val bigLabel: TextUnit,     // CH, VOL, OK
    val status: TextUnit,       // the gray status line
    val pillText: TextUnit,     // YouTube, Netflix
    val holdText: TextUnit,     // "HOLD" on Power
    val dpadCut: Dp = 0.dp,     // only on very short screens: how much shorter the D-pad gets (it keeps its width)
) {
    val dpadHeight: Dp get() = dpadWidth / DPAD_RATIO - dpadCut
    val topRowHeight: Dp get() = key + ringSpace

    // Every size times `s`. (Text too: sp × s.)
    fun scaledBy(s: Float) = RemoteDimens(
        sidePadding * s, key * s, ringSpace * s, ringStroke * s, smallGap * s, keyCorner * s,
        pillCorner * s, pillPadding * s, pillPaddingTight * s, pillSpacing * s, pillSpacingTight * s,
        barWidth * s, blockHeight * s, middleGap * s, dpadWidth * s, dpadCorner * s, arrowGap * s, ringGap * s,
        okCorner * s, bottomKeyHeight * s, statusCorner * s, statusPadding * s, signGap * s,
        statusDot * s, spinner * s, spinnerStroke * s, colorLineWidth * s, colorLineHeight * s, shake * s,
        icon * s, arrowIcon * s, pillIcon * s, chevron * s,
        label * s, bigLabel * s, status * s, pillText * s, holdText * s,
    )

    companion object {
        // The sizes on the reference phone (411 dp wide).
        val reference = RemoteDimens(
            sidePadding = 16.dp, key = 56.dp, ringSpace = 12.dp, ringStroke = 3.dp,
            smallGap = 8.dp, keyCorner = 14.dp, pillCorner = 26.dp,
            pillPadding = 12.dp, pillPaddingTight = 8.dp, pillSpacing = 8.dp, pillSpacingTight = 6.dp,
            barWidth = 64.dp, blockHeight = 226.dp, middleGap = 6.dp,
            dpadWidth = 379.dp, dpadCorner = 36.dp, arrowGap = 6.dp, ringGap = 12.dp, okCorner = 20.dp,
            bottomKeyHeight = 56.dp,
            statusCorner = 12.dp, statusPadding = 6.dp, signGap = 6.dp, statusDot = 8.dp,
            spinner = 12.dp, spinnerStroke = 2.dp, colorLineWidth = 16.dp, colorLineHeight = 2.dp, shake = 8.dp,
            icon = 26.dp, arrowIcon = 28.dp, pillIcon = 20.dp, chevron = 18.dp,
            label = 16.sp, bigLabel = 20.sp, status = 13.sp, pillText = 16.sp, holdText = 12.sp,
        )
    }
}

// The sizes for one phone, plus the remote's width (centered on wider screens).
private class RemoteLayout(val d: RemoteDimens, val width: Dp)

// Works out the remote for a safe area `maxWidth` x `maxHeight`.
private fun remoteLayout(maxWidth: Dp, maxHeight: Dp): RemoteLayout {
    // 1. One scale: as big as fits both the width and the height, like the reference phone.
    val room = min(maxWidth, MAX_REMOTE_WIDTH)
    val scale = minOf(room.value / REFERENCE_WIDTH, maxHeight.value / REFERENCE_HEIGHT).coerceIn(SCALE_MIN, SCALE_MAX)
    var d = RemoteDimens.reference.scaledBy(scale)

    // 2. Keys stay big enough for a finger (only matters on very small phones).
    d = d.copy(
        key = max(d.key, MIN_TAP),
        bottomKeyHeight = max(d.bottomKeyHeight, MIN_TAP),
        blockHeight = max(d.blockHeight, MIN_TAP * 3 + d.middleGap * 2),
    )

    // 3. The remote's width; a wider phone (or a tablet) gets empty space left and right, the remote in the middle.
    val width = min(room, (REFERENCE_WIDTH * scale).dp)
    d = d.copy(dpadWidth = min(d.dpadWidth, width - d.sidePadding * 2))

    // 4. The height. The six sections have fixed heights; the 6 Gap()s share what is left (the screen does that).
    // Here we only make sure each gap gets at least MIN_GAP. On a very short screen (only a 320 x 640 phone so far)
    // the CH/VOL block gives up height first, then the D-pad gets a little shorter. The D-pad keeps its full width,
    // so its edges still line up with every other row.
    val sections = d.topRowHeight + d.key + d.blockHeight + d.dpadHeight + d.bottomKeyHeight * 2
    var missing = d.sidePadding + sections + MIN_GAP * GAPS - maxHeight
    if (missing > 0.dp) {
        val blockTake = min(missing, max(d.blockHeight - (MIN_TAP * 3 + d.middleGap * 2), 0.dp))
        missing -= blockTake
        val dpadTake = min(max(missing, 0.dp), max(d.dpadHeight - MIN_TAP * 3, 0.dp))
        d = d.copy(blockHeight = d.blockHeight - blockTake, dpadCut = dpadTake)
    }
    return RemoteLayout(d, width)
}

// One flexible gap between two sections. weight(1f): all the gaps share the height left over equally.
@Composable
private fun ColumnScope.Gap() = Spacer(Modifier.weight(1f))

// ---------- The screen ----------

// What the middle of the top row shows: a title (the TV's name, or "Searching for TVs..."),
// an optional second line ("Connected"), and the little sign before it.
data class TopStatus(val title: String, val detail: String?, val sign: StatusSign)

// GREEN / RED: a colored dot. BUSY: a small spinning circle (searching, connecting).
enum class StatusSign { GREEN, RED, BUSY }

// The whole remote, exactly one screen tall: it never scrolls. Buttons stay in fixed places so users always find them.
// The screen doesn't know which TV brand it talks to: it hands each key to onPress (the TV manager).
// connected = false: buttons look the same, but tapping one opens the TV list (onStatusClick) instead.
// onStatusClick: tapping the TV name opens the TV list. onType: text typed in the keyboard window.
// `modifier` must give it the safe area (MainActivity does: WindowInsets.safeDrawing). The remote adds its own padding.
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
        // Power also goes to the manager when not connected: it may wake a TV that is off (Wake-on-LAN).
        if (connected || key == RemoteKey.POWER) onPress(key)
        else onStatusClick()          // no TV yet: show the TV list instead of doing nothing
    }
    // Is the "Type on the TV" window open? The Keyboard button opens it.
    var typing by remember { mutableStateOf(false) }

    // BoxWithConstraints: a Box that tells its content how much room it really has (maxWidth, maxHeight).
    // From that we work out the one scale for the whole remote.
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val layout = remoteLayout(maxWidth, maxHeight)
        val d = layout.d
        val key = Modifier.size(d.key)            // the size of every small square button

        // Does "YouTube" fit in a pill with the normal padding? If not, both pills use a tighter padding and icon gap.
        // rememberTextMeasurer: measures how wide a text will be, before it is drawn.
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        fun nameWidth(style: TextStyle) = with(density) { measurer.measure(LONGEST_APP_NAME, style).size.width.toDp() }
        val pillWidth = (layout.width - d.sidePadding * 2 - d.key * 2 - d.smallGap * 3) / 2
        val pillLook = if (d.pillPadding * 2 + d.pillIcon + d.pillSpacing + nameWidth(pillStyle(d)) <= pillWidth) {
            PillLook(d.pillPadding, d.pillSpacing)
        } else {
            // Tight: the name may shrink to 12 sp. If even that doesn't fit (a big font size setting on a small
            // phone), the side padding gets smaller too, down to 2 dp, so the name is never cut off.
            val smallest = pillStyle(d).copy(
                fontSize = if (d.pillText.value > PILL_TEXT_MIN.value) PILL_TEXT_MIN else d.pillText
            )
            val room = (pillWidth - d.pillIcon - d.pillSpacingTight - nameWidth(smallest) - 1.dp) / 2
            PillLook(room.coerceIn(2.dp, d.pillPaddingTight), d.pillSpacingTight)
        }

        // Six sections with fixed heights, and a Gap() between them and below the last one.
        // Each Gap() is weight(1f), so the height left over is shared equally: no section ever stretches.
        Column(
            Modifier
                .width(layout.width)                       // centered (contentAlignment above) on wide screens
                .fillMaxHeight()
                .padding(start = d.sidePadding, end = d.sidePadding, top = d.sidePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Top row: Input | TV name + status | Power
            Row(Modifier.fillMaxWidth().height(d.topRowHeight), verticalAlignment = Alignment.CenterVertically) {
                // As wide as the Power button, so the TV name sits exactly in the middle.
                Box(Modifier.width(d.topRowHeight), contentAlignment = Alignment.CenterStart) {
                    IconKey(R.drawable.ic_input, "Input", d, key) { press(RemoteKey.INPUT) }
                }
                StatusArea(
                    status, d, onClick = onStatusClick,
                    modifier = Modifier.weight(1f),            // takes all the space between the two buttons
                )
                PowerButton(
                    d = d,
                    onPower = { press(RemoteKey.POWER) },
                    onTooShort = { vibrate() },                // the button shakes and shows "HOLD" by itself
                )
            }

            Gap()

            // 2. App row: Settings | YouTube | Netflix | Keyboard, all as tall as a small key.
            // Settings and Keyboard keep their square size; the two pills share the rest equally.
            Row(
                Modifier.fillMaxWidth().height(d.key),
                horizontalArrangement = Arrangement.spacedBy(d.smallGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconKey(R.drawable.ic_settings, "Settings", d, key) { press(RemoteKey.SETTINGS) }
                AppButton("YouTube", R.drawable.ic_play_arrow, d, pillLook) { press(RemoteKey.YOUTUBE) }
                AppButton("Netflix", R.drawable.ic_movie, d, pillLook) { press(RemoteKey.NETFLIX) }
                // Opens the Type window. If the TV can't take text, the manager shows a short message.
                IconKey(R.drawable.ic_keyboard, "Keyboard", d, key) {
                    vibrate()
                    if (connected) typing = true else onStatusClick()
                }
            }

            Gap()

            // 3. CH bar | Back, Home, Mute | VOL bar. The three middle keys fill all the space between the bars:
            // each takes a third of the height (weight(1f)), with small gaps between them.
            Row(
                Modifier.fillMaxWidth().height(d.blockHeight),
                horizontalArrangement = Arrangement.spacedBy(d.smallGap),
            ) {
                RockerBar("CH", RemoteKey.CHANNEL_UP, RemoteKey.CHANNEL_DOWN,
                    R.drawable.ic_keyboard_arrow_up, R.drawable.ic_keyboard_arrow_down, d, press, connected)
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(d.middleGap)
                ) {
                    val wide = Modifier.fillMaxWidth().weight(1f)
                    IconKey(R.drawable.ic_arrow_back, "Back", d, wide) { press(RemoteKey.BACK) }
                    IconKey(R.drawable.ic_home, "Home", d, wide) { press(RemoteKey.HOME) }
                    IconKey(R.drawable.ic_volume_off, "Mute", d, wide) { press(RemoteKey.MUTE) }
                }
                RockerBar("VOL", RemoteKey.VOLUME_UP, RemoteKey.VOLUME_DOWN,
                    R.drawable.ic_add, R.drawable.ic_remove, d, press, connected)
            }

            Gap()

            // 4. D-pad, centered.
            Box(Modifier.fillMaxWidth().height(d.dpadHeight), contentAlignment = Alignment.Center) {
                DPad(press, connected, d)
            }

            Gap()

            // 5. Media row: full width like every other row; four keys share it equally (weight(1f)).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.smallGap)) {
                val wide = Modifier.weight(1f).height(d.bottomKeyHeight)
                IconKey(R.drawable.ic_fast_rewind, "Rewind", d, wide) { press(RemoteKey.REWIND) }
                IconKey(R.drawable.ic_play_pause, "Play or pause", d, wide) { press(RemoteKey.PLAY_PAUSE) }
                IconKey(R.drawable.ic_stop, "Stop", d, wide) { press(RemoteKey.STOP) }
                IconKey(R.drawable.ic_fast_forward, "Fast forward", d, wide) { press(RemoteKey.FAST_FORWARD) }
            }

            Gap()

            // 6. Color row: built exactly like the media row.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.smallGap)) {
                val wide = Modifier.weight(1f).height(d.bottomKeyHeight)
                ColorKey("A", RemoteColors.Red, d, wide) { press(RemoteKey.RED) }
                ColorKey("B", RemoteColors.Green, d, wide) { press(RemoteKey.GREEN) }
                ColorKey("C", RemoteColors.Yellow, d, wide) { press(RemoteKey.YELLOW) }
                ColorKey("D", RemoteColors.Blue, d, wide) { press(RemoteKey.BLUE) }
            }

            Gap()     // the same gap below the last row
        }
    }

    if (typing) {
        TypeDialog(
            onSend = { text -> onType(text); typing = false },
            onDismiss = { typing = false },
        )
    }
}

// ---------- Text ----------

// The longest app name: if it fits, both pills use the normal padding (so they always look the same).
private const val LONGEST_APP_NAME = "YouTube"

// The text styles, at this phone's scale.
private fun labelStyle(d: RemoteDimens) = TextStyle(fontSize = d.label, fontWeight = FontWeight.SemiBold, color = RemoteColors.Icon)
private fun bigLabelStyle(d: RemoteDimens) = TextStyle(fontSize = d.bigLabel, fontWeight = FontWeight.Bold, color = RemoteColors.Icon)
private fun statusStyle(d: RemoteDimens) = TextStyle(fontSize = d.status, color = RemoteColors.StatusText)
private fun pillStyle(d: RemoteDimens) = TextStyle(fontSize = d.pillText, fontWeight = FontWeight.Bold, color = RemoteColors.Icon)

// One line of text that never wraps. If it doesn't fit (for example with a big font size in the phone's settings),
// it gets smaller step by step instead, down to `minSize` (60% of its size unless given).
// `overflow`: what happens if even minSize doesn't fit: "…" by default.
@Composable
private fun FitText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    minSize: TextUnit = style.fontSize * 0.6f,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text,
        modifier = modifier,
        style = if (textAlign != null) style.copy(textAlign = textAlign) else style,
        maxLines = 1,
        softWrap = false,
        overflow = overflow,
        autoSize = TextAutoSize.StepBased(
            minFontSize = if (minSize.value < style.fontSize.value) minSize else style.fontSize,
            maxFontSize = style.fontSize,
            stepSize = 0.5.sp,
        ),
    )
}

// YouTube / Netflix labels shrink down to this before anything else happens (never "…").
private val PILL_TEXT_MIN = 12.sp

// Inside a YouTube / Netflix pill: space at the left and right edge, and between the icon and the name.
private class PillLook(val padding: Dp, val spacing: Dp)

// ---------- Top row ----------

// The middle of the top row. Two lines ("LG 55UQ7570PUJ ›" over "● Connected"), or one line when there's
// no second line ("◌ Searching for TVs... ›"). The small chevron says "tap me": it opens the TV list.
@Composable
private fun StatusArea(status: TopStatus, d: RemoteDimens, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(d.statusCorner))
            .clickable(onClick = onClick, onClickLabel = "Choose a TV")
            .padding(vertical = d.statusPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (status.detail == null) {
            // One line: the sign, the title, the chevron.
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusSignView(status.sign, d)
                Spacer(Modifier.width(d.signGap))
                TitleWithChevron(status.title, d)
            }
        } else {
            TitleWithChevron(status.title, d)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusSignView(status.sign, d)
                Spacer(Modifier.width(d.signGap))
                FitText(status.detail, statusStyle(d))
            }
        }
    }
}

// The TV name with a small ">" after it. A long name shrinks a little, then ends with "…", but the chevron always
// stays visible: weight(1f, fill = false) lets the name take only the room the chevron leaves.
@Composable
private fun TitleWithChevron(title: String, d: RemoteDimens) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FitText(title, labelStyle(d), Modifier.weight(1f, fill = false))
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = RemoteColors.Icon, modifier = Modifier.size(d.chevron))
    }
}

// The little sign before the status: a green or red dot, or a small spinning circle.
@Composable
private fun StatusSignView(sign: StatusSign, d: RemoteDimens) {
    when (sign) {
        StatusSign.GREEN -> Box(Modifier.size(d.statusDot).clip(CircleShape).background(RemoteColors.Connected))
        StatusSign.RED -> Box(Modifier.size(d.statusDot).clip(CircleShape).background(RemoteColors.Disconnected))
        // CircularProgressIndicator with no progress value spins until it is removed.
        StatusSign.BUSY -> CircularProgressIndicator(
            Modifier.size(d.spinner), color = RemoteColors.Icon, strokeWidth = d.spinnerStroke,
        )
    }
}

// Solid red rounded-square Power button. It only sends after a 0.5 s hold, so a stray tap can't turn the TV off.
// While held, a red line runs around it (following its rounded-square shape), starting at the top.
// A quick tap sends nothing: the button shakes and shows "HOLD" for 1.5 s instead.
@Composable
private fun PowerButton(d: RemoteDimens, onPower: () -> Unit, onTooShort: () -> Unit) {
    // Animatable: a number that can move smoothly from one value to another over time.
    // Here it is how far the ring has run around: 0 = not at all, 1 = all the way.
    val ring = remember { Animatable(0f) }
    // The gesture code below starts once; these always give it the newest values.
    val currentOnPower by rememberUpdatedState(onPower)
    val currentOnTooShort by rememberUpdatedState(onTooShort)

    // How far the button is pushed sideways right now: -1 to 1, times d.shake.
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
                -1f at 40
                1f at 90
                -0.75f at 140
                0.75f at 190
                -0.375f at 240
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
            .offset { IntOffset((d.shake * shake.value).roundToPx(), 0) }
            .size(d.topRowHeight)
            // drawBehind: draw freely (lines, shapes) behind this box's content.
            .drawBehind {
                if (ring.value <= 0f) return@drawBehind
                val stroke = d.ringStroke.toPx()
                // The ring sits in the space around the button, so its corners are a bit rounder than the button's.
                val corner = (d.keyCorner + d.ringSpace / 2).toPx() - stroke / 2
                val outline = roundedSquareFromTop(
                    Rect(stroke / 2, stroke / 2, size.width - stroke / 2, size.height - stroke / 2), corner
                )
                // PathMeasure: measures a path's length and cuts out a piece of it. We draw only the first part.
                val measure = PathMeasure().apply { setPath(outline, false) }
                val part = Path()
                measure.getSegment(0f, measure.length * ring.value, part, true)
                drawPath(part, RemoteColors.Power, style = Stroke(width = stroke))
            }
            .pointerInput(Unit) {
                coroutineScope {
                    detectTapGestures(onPress = {
                        // Run the ring around in 0.5 s. If it gets all the way, send Power.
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
            Modifier.size(d.key).clip(RoundedCornerShape(d.keyCorner)).background(RemoteColors.Power),
            contentAlignment = Alignment.Center
        ) {
            if (showHold) {
                FitText("HOLD", TextStyle(fontSize = d.holdText, fontWeight = FontWeight.Bold, color = RemoteColors.Icon))
            } else {
                Icon(painterResource(R.drawable.ic_power_settings_new), null, tint = RemoteColors.Icon, modifier = Modifier.size(d.icon))
            }
        }
    }
}

// The outline of a rounded square, starting at the middle of the top edge and going clockwise.
// (Starting at the top is what makes the Power ring start at 12 o'clock.)
private fun roundedSquareFromTop(r: Rect, corner: Float): Path = Path().apply {
    val c = corner * 2
    moveTo(r.center.x, r.top)
    lineTo(r.right - corner, r.top)
    arcTo(Rect(r.right - c, r.top, r.right, r.top + c), -90f, 90f, false)
    lineTo(r.right, r.bottom - corner)
    arcTo(Rect(r.right - c, r.bottom - c, r.right, r.bottom), 0f, 90f, false)
    lineTo(r.left + corner, r.bottom)
    arcTo(Rect(r.left, r.bottom - c, r.left + c, r.bottom), 90f, 90f, false)
    lineTo(r.left, r.top + corner)
    arcTo(Rect(r.left, r.top, r.left + c, r.top + c), 180f, 90f, false)
    close()
}

// ---------- Buttons ----------

// The base of every button: a dark gray rounded square, sized by the modifier, with something in the middle.
// content: @Composable () -> Unit means "a piece of screen the caller passes in" (an icon, a letter...).
@Composable
private fun Key(
    description: String,       // what a screen reader (TalkBack) says
    d: RemoteDimens,
    modifier: Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(d.keyCorner))
            .background(RemoteColors.Key)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// A button with a white icon. The modifier sets its size: a small square, or a wide key (Back, Home, Mute, media).
@Composable
private fun IconKey(
    @DrawableRes icon: Int,
    description: String,
    d: RemoteDimens,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Key(description, d, modifier, onClick) {
        Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(d.icon))
    }
}

// One of the four color buttons: dark gray like the others, a letter with a short colored line under it.
@Composable
private fun ColorKey(letter: String, color: Color, d: RemoteDimens, modifier: Modifier, onClick: () -> Unit) {
    Key("Button $letter", d, modifier, onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FitText(letter, labelStyle(d))
            Box(
                Modifier.width(d.colorLineWidth).height(d.colorLineHeight)
                    .clip(RoundedCornerShape(d.colorLineHeight / 2)).background(color)
            )
        }
    }
}

// A pill button that opens an app on the TV: a plain white icon, then the app's name, centered together.
// No brand logos (Google Play rule). RowScope: this button lives inside a Row, so it may use weight().
// `look`: the side padding and icon gap, smaller on narrow pills so the name still fits.
@Composable
private fun RowScope.AppButton(name: String, @DrawableRes icon: Int, d: RemoteDimens, look: PillLook, onClick: () -> Unit) {
    Row(
        Modifier
            .weight(1f)                          // YouTube and Netflix get exactly the same width
            .fillMaxHeight()                     // as tall as the row (one small key)
            .clip(RoundedCornerShape(d.pillCorner))
            .background(RemoteColors.Key)
            .clickable(onClick = onClick)
            .padding(horizontal = look.padding),
        horizontalArrangement = Arrangement.spacedBy(look.spacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, tint = RemoteColors.Icon, modifier = Modifier.size(d.pillIcon))
        // weight(1f, fill = false): the name may use the rest of the pill, but no more, so it never runs past the edge.
        // Shrinks step by step (down to 12 sp) if it doesn't fit; never shows "…".
        FitText(name, pillStyle(d), Modifier.weight(1f, fill = false), minSize = PILL_TEXT_MIN, overflow = TextOverflow.Clip)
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
    d: RemoteDimens,
    press: (RemoteKey) -> Unit,
    repeats: Boolean,
) {
    val bar = RoundedCornerShape(d.barWidth / 2)
    Column(
        Modifier.width(d.barWidth).fillMaxHeight().clip(bar).background(RemoteColors.Key),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // weight(1f): each key takes half of what's left after the label.
        val half = Modifier.fillMaxWidth().weight(1f)
        HoldKey(upIcon, "$label up", upKey, press, repeats, half, bar, iconSize = d.icon)
        FitText(label, bigLabelStyle(d))
        HoldKey(downIcon, "$label down", downKey, press, repeats, half, bar, iconSize = d.icon)
    }
}

// ---------- D-pad ----------

// The D-pad: a wide rounded rectangle, cut along its diagonals into four arrow keys, with dark gaps
// between them, a dark gap ring, and the wide OK key in the middle. 1.5 times wider than tall.
@Composable
private fun DPad(press: (RemoteKey) -> Unit, repeats: Boolean, d: RemoteDimens, modifier: Modifier = Modifier) {
    val width = d.dpadWidth
    val height = d.dpadHeight
    // OK is always the same share of the D-pad.
    val okWidth = width * OK_SHARE_OF_DPAD_WIDTH
    val okHeight = okWidth / OK_RATIO
    // The hole the arrows leave for OK: OK plus the gap ring on every side.
    val hole = DpRect(okWidth + d.ringGap * 2, okHeight + d.ringGap * 2, d.okCorner + d.ringGap)
    // Each arrow's icon sits halfway between the hole and the outer edge.
    val upDownIcon = (height + hole.height) / 4
    val leftRightIcon = (width + hole.width) / 4
    val shapes = DPadShapes(hole, d.arrowGap, d.dpadCorner)

    Box(modifier.width(width).height(height), contentAlignment = Alignment.Center) {
        ArrowKey(0, R.drawable.ic_keyboard_arrow_up, "Up", RemoteKey.UP, shapes, upDownIcon, d, press, repeats)
        ArrowKey(1, R.drawable.ic_keyboard_arrow_right, "Right", RemoteKey.RIGHT, shapes, leftRightIcon, d, press, repeats)
        ArrowKey(2, R.drawable.ic_keyboard_arrow_down, "Down", RemoteKey.DOWN, shapes, upDownIcon, d, press, repeats)
        ArrowKey(3, R.drawable.ic_keyboard_arrow_left, "Left", RemoteKey.LEFT, shapes, leftRightIcon, d, press, repeats)
        // OK: a lighter wide rounded rectangle, "OK" exactly in the middle.
        Box(
            Modifier
                .width(okWidth)
                .height(okHeight)
                .clip(RoundedCornerShape(d.okCorner))
                .background(RemoteColors.KeyLight)
                .clickable(onClickLabel = "OK") { press(RemoteKey.OK) },
            contentAlignment = Alignment.Center
        ) {
            FitText("OK", bigLabelStyle(d), textAlign = TextAlign.Center)
        }
    }
}

// A rounded rectangle's size and corner, in dp (the hole around OK).
private data class DpRect(val width: Dp, val height: Dp, val corner: Dp)

// What every arrow shape needs: the hole around OK, the gap between arrows, the D-pad's corners.
private data class DPadShapes(val hole: DpRect, val gap: Dp, val corner: Dp)

// One arrow of the D-pad. `turns` = how many quarter turns clockwise from Up: 0 Up, 1 Right, 2 Down, 3 Left.
// It covers the whole D-pad box, but its shape (ArrowShape) cuts it down to its own quarter,
// and taps outside that shape go through to the other arrows.
@Composable
private fun ArrowKey(
    turns: Int,
    @DrawableRes icon: Int,
    description: String,
    key: RemoteKey,
    shapes: DPadShapes,
    iconDistance: Dp,            // how far from the middle the icon sits
    d: RemoteDimens,
    press: (RemoteKey) -> Unit,
    repeats: Boolean,
) {
    val shape = remember(turns, shapes) { ArrowShape(turns, shapes) }
    val (dx, dy) = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)[turns]   // which way: up, right, down, left
    HoldKey(
        icon, description, key, press, repeats,
        modifier = Modifier.fillMaxSize(),
        shape = shape,
        color = RemoteColors.Key,
        iconSize = d.arrowIcon,
        iconModifier = Modifier.offset(x = iconDistance * dx, y = iconDistance * dy),
    )
}

// The shape of one D-pad arrow: the part of the big rounded rectangle between two of its diagonals,
// minus the hole for OK. Each diagonal edge is moved in by half a gap, so neighbors have a dark gap between them.
// Shape: tells Compose the outline of a box; clip() uses it both to draw and to decide which taps land on the box.
private class ArrowShape(private val turns: Int, private val s: DPadShapes) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val center = size.center
        val halfGap = with(density) { s.gap.toPx() } / 2

        // The whole D-pad, and the hole in the middle.
        val outer = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(with(density) { s.corner.toPx() })))
        }
        val holePath = with(density) {
            val half = Offset(s.hole.width.toPx() / 2, s.hole.height.toPx() / 2)
            Path().apply { addRoundRect(RoundRect(Rect(center - half, center + half), CornerRadius(s.hole.corner.toPx()))) }
        }

        // From the middle to the two corners on this arrow's side, and the way the arrow points.
        val tl = Offset(-size.width / 2, -size.height / 2)
        val tr = Offset(size.width / 2, -size.height / 2)
        val br = Offset(size.width / 2, size.height / 2)
        val bl = Offset(-size.width / 2, size.height / 2)
        val (c1, c2, way) = when (turns) {
            0 -> Triple(tl, tr, Offset(0f, -1f))
            1 -> Triple(tr, br, Offset(1f, 0f))
            2 -> Triple(br, bl, Offset(0f, 1f))
            else -> Triple(bl, tl, Offset(-1f, 0f))
        }
        // A wedge with its tip on the arrow's axis, its sides parallel to the two diagonals and halfGap away from them.
        // How far out the tip must go for that: halfGap / sin(angle between the diagonal and the axis).
        val c1Length = sqrt(c1.x * c1.x + c1.y * c1.y)
        val sinAngle = abs(c1.x * way.y - c1.y * way.x) / c1Length
        val tip = center + way * (halfGap / sinAngle)
        val wedge = Path().apply {
            moveTo(tip.x, tip.y)
            (tip + c1 * 3f).let { lineTo(it.x, it.y) }      // far past the corner, so the wedge covers it
            (tip + c2 * 3f).let { lineTo(it.x, it.y) }
            close()
        }
        // Keep the part of the D-pad inside the wedge, then cut out the hole.
        val quarter = Path.combine(PathOperation.Intersect, outer, wedge)
        return Outline.Generic(Path.combine(PathOperation.Difference, quarter, holePath))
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
    shape: Shape,
    color: Color = Color.Transparent,         // the key's own color (the bars draw theirs behind it)
    iconSize: Dp,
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
// Opened by the Keyboard button. (A normal Android dialog: not scaled.)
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
// The padding copies the real phone's system bars: 24 dp status bar on top, 48 dp gesture bar at the bottom.
// What is left is the safe area the remote gets in the app. So if it fits here, it fits on a real phone of that size.
@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    TVRemoteTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(RemoteColors.Background)
                .padding(top = 24.dp, bottom = 48.dp)
        ) {
            content()
        }
    }
}

@Preview(name = "Small phone 320x640", showBackground = true, backgroundColor = 0xFF121214, widthDp = 320, heightDp = 640)
@Preview(name = "Reference phone 411x891", showBackground = true, backgroundColor = 0xFF121214, widthDp = 411, heightDp = 891)
@Preview(name = "Big phone 430x932", showBackground = true, backgroundColor = 0xFF121214, widthDp = 430, heightDp = 932)
@Preview(name = "Tall phone 360x800", showBackground = true, backgroundColor = 0xFF121214, widthDp = 360, heightDp = 800)
@Preview(name = "Small tablet 600x960", showBackground = true, backgroundColor = 0xFF121214, widthDp = 600, heightDp = 960)
@Preview(name = "Small phone 320x640, font 130%", showBackground = true, backgroundColor = 0xFF121214, widthDp = 320, heightDp = 640, fontScale = 1.3f)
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
@Preview(name = "Searching (small phone)", showBackground = true, backgroundColor = 0xFF121214, widthDp = 320, heightDp = 640)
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
@Preview(name = "Pairing (reference phone)", showBackground = true, backgroundColor = 0xFF121214, widthDp = 411, heightDp = 891)
@Composable
fun RemoteScreenPairingPreview() {
    PreviewFrame {
        RemoteScreen(
            status = TopStatus("LG 55UQ7570PUJ", "Press Accept on the TV", StatusSign.BUSY),
            connected = false, onPress = {}, onStatusClick = {},
        )
    }
}
