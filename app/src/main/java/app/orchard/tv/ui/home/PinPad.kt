package app.orchard.tv.ui.home

import app.orchard.tv.ui.components.smoothBorder
import androidx.compose.animation.core.animateFloatAsState
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orchard.tv.R
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type

/** [Verify] checks the PIN without unlocking the rest for a while (Kids mode: leaving it, more time). */
enum class PinMode { Unlock, Verify, Create }

private const val ARROW_PIN_LENGTH = 4
private const val NEW_NUMERIC_PIN_LENGTH = 6

/**
 * The parental PIN: digits, from the remote's number keys or the keypad on screen
 * (most remotes here have no number keys), or four arrow keys (AerialSettings.pinArrows).
 * [PinMode.Create] asks which kind, then asks twice and stores it.
 */
@Composable
fun PinPad(visible: Boolean, mode: PinMode?, onDone: () -> Unit, onCancel: () -> Unit, fromControlCenter: Boolean = false) {
    BackHandler(enabled = visible, onBack = onCancel)
    // The mode is gone once the overlay changes; keep the last one while the panel fades out.
    var shown by remember { mutableStateOf(mode) }
    var shownInControlCenter by remember { mutableStateOf(fromControlCenter) }
    if (mode != null) {
        shown = mode
        shownInControlCenter = fromControlCenter
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = Motion.EaseOut)) + scaleIn(tween(300, easing = Motion.Drawer), initialScale = 0.94f),
        exit = fadeOut(tween(150, easing = Motion.EaseOut)) + scaleOut(tween(150, easing = Motion.EaseOut), targetScale = 0.97f),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Each opening starts empty: the panel leaves composition while hidden.
        shown?.let { PinPanel(it, onDone, onCancel, shownInControlCenter) }
    }
}

@Composable
private fun PinPanel(mode: PinMode, onDone: () -> Unit, onCancel: () -> Unit, fromControlCenter: Boolean) {
    var entered by remember { mutableStateOf("") }
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    // Null while a new PIN's kind is still to be chosen.
    var arrows by remember { mutableStateOf(if (mode != PinMode.Create) AerialSettings.pinArrows else null) }
    val one = remember { FocusRequester() }
    val choice = remember { FocusRequester() }
    val pad = remember { FocusRequester() }
    LaunchedEffect(arrows) {
        withFrameNanos { }
        runCatching {
            when (arrows) {
                null -> choice.requestFocus()
                true -> pad.requestFocus()
                false -> one.requestFocus()
            }
        }
    }

    fun complete(pin: String) {
        when (mode) {
            PinMode.Unlock -> if (AerialSettings.unlock(pin)) onDone() else error = R.string.pin_wrong
            PinMode.Verify -> if (AerialSettings.pinMatches(pin)) onDone() else error = R.string.pin_wrong
            PinMode.Create -> when (val earlier = first) {
                null -> { first = pin; error = null }
                pin -> { AerialSettings.choosePin(pin, arrows = arrows == true); onDone() }
                else -> { first = null; error = R.string.pin_mismatch }
            }
        }
        entered = ""
    }

    val pinLength = when {
        arrows == true -> ARROW_PIN_LENGTH
        mode == PinMode.Create -> NEW_NUMERIC_PIN_LENGTH
        else -> AerialSettings.pinLength
    }
    fun type(digit: Char) {
        if (entered.length >= pinLength) return
        error = null
        entered += digit
        if (entered.length == pinLength) complete(entered)
    }

    fun erase() { entered = entered.dropLast(1) }

    val title = when {
        mode != PinMode.Create -> R.string.pin_enter
        first == null -> R.string.pin_create
        else -> R.string.pin_confirm
    }
    val hint = when {
        arrows == null -> R.string.pin_kind_hint
        arrows == true -> if (mode == PinMode.Create) R.string.pin_arrows_create_hint else R.string.pin_arrows_hint
        mode == PinMode.Create -> R.string.pin_create_hint
        else -> R.string.pin_enter_hint
    }

    Box(
        Modifier
            .fillMaxSize()
            .dismissOnTap(onCancel)
            .background(Color.Black.copy(alpha = 0.45f))
            .onPreviewKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                if (arrows == true) {
                    // Every arrow is an entry, never a move; OK does nothing. Ups go too, so no
                    // control below sees a key it did not see go down.
                    val symbol = ARROWS[code]
                    if (symbol == null && code != NativeKeyEvent.KEYCODE_DPAD_CENTER && code != NativeKeyEvent.KEYCODE_ENTER) return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0 && symbol != null) type(symbol)
                    return@onPreviewKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown || arrows == null) return@onPreviewKeyEvent false
                when (code) {
                    in NativeKeyEvent.KEYCODE_0..NativeKeyEvent.KEYCODE_9 -> { type('0' + (code - NativeKeyEvent.KEYCODE_0)); true }
                    NativeKeyEvent.KEYCODE_DEL -> { erase(); true }
                    else -> false
                }
            },
        contentAlignment = if (fromControlCenter) Alignment.TopEnd else Alignment.Center,
    ) {
        Column(
            Modifier
                .then(if (fromControlCenter) Modifier.padding(top = 30.dp, end = 28.dp) else Modifier)
                .width(450.dp)
                .consumeTaps()
                .liquidGlass(22.dp, controlCenter = fromControlCenter)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (fromControlCenter) {
                BasicText(stringResource(R.string.pin_parent_title), style = Type.Title.copy(fontSize = 23.sp),
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Hairline))
            } else BasicText(stringResource(title), style = Type.Title)
            Spacer(Modifier.height(8.dp))
            BasicText(
                when {
                    error != null -> stringResource(error ?: hint)
                    fromControlCenter && arrows == false -> stringResource(R.string.pin_digit_count, pinLength)
                    else -> stringResource(hint)
                },
                style = Type.Caption.copy(color = if (error != null) Palette.Red else Palette.SecondaryLabel, textAlign = TextAlign.Center),
                modifier = Modifier.widthIn(max = 340.dp),
            )
            if (arrows == null) {
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PinKey(onClick = { arrows = false }, focusRequester = choice, width = 150.dp) { fg ->
                        BasicText(stringResource(R.string.pin_kind_digits), style = Type.Headline.copy(color = fg))
                    }
                    PinKey(onClick = { arrows = true }, width = 150.dp) { fg ->
                        BasicText(stringResource(R.string.pin_kind_arrows), style = Type.Headline.copy(color = fg))
                    }
                }
                return@Column
            }
            Spacer(Modifier.height(18.dp))
            // Focus sits on the dots while arrows are typed, so the keys reach the panel.
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = if (arrows == true) Modifier.focusRequester(pad).focusable() else Modifier,
            ) {
                repeat(pinLength) { i ->
                    Box(
                        Modifier.size(10.dp).clip(CircleShape)
                            .background(if (i < entered.length) Palette.Label else Color.Transparent)
                            .border(1.dp, Palette.Label, CircleShape),
                    )
                }
            }
            if (arrows == true) return@Column
            Spacer(Modifier.height(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("12345", "67890").forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { digit ->
                            PinKey(onClick = { type(digit) }, focusRequester = if (digit == '1') one else null, width = 78.dp) { fg ->
                                BasicText(digit.toString(), style = Type.Headline.copy(color = fg))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                    PinKey(onClick = ::erase, width = 84.dp) { fg ->
                        BasicText(stringResource(R.string.pin_key_erase), style = Type.Callout.copy(color = fg))
                    }
                    PinKey(onClick = onCancel, width = 88.dp) { fg ->
                        BasicText(stringResource(R.string.pin_key_cancel), style = Type.Callout.copy(color = fg))
                    }
                }
            }
        }
    }
}

/** How an arrow key is kept in an arrow PIN. */
private val ARROWS = mapOf(
    NativeKeyEvent.KEYCODE_DPAD_UP to 'U',
    NativeKeyEvent.KEYCODE_DPAD_DOWN to 'D',
    NativeKeyEvent.KEYCODE_DPAD_LEFT to 'L',
    NativeKeyEvent.KEYCODE_DPAD_RIGHT to 'R',
)

@Composable
private fun PinKey(onClick: () -> Unit, focusRequester: FocusRequester? = null, width: Dp = 64.dp, content: @Composable (Color) -> Unit) {
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.02f) { state ->
        // 焦点同样改成液态：白 0.10 底 + 1.5dp 白 0.55 描边，数字保持白色（原来是纯白键 + 暗字）。
        val bg by animateColorAsState(if (state.focused) Color.White.copy(alpha = 0.10f) else Palette.Fill, tween(140, easing = Motion.EaseOut), label = "pin-key")
        val edge by animateFloatAsState(if (state.focused) 0.55f else 0f, tween(140, easing = Motion.EaseOut), label = "pin-key-edge")
        val shape = RoundedCornerShape(8.dp)
        Box(Modifier.size(width, 34.dp).smoothBorder(1.5.dp, Color.White.copy(alpha = edge * liquidRingScale), 8.dp)
            .focusLens(state.focused, 8.dp, rememberFocusGleam(state.focused)).background(bg, shape)
            .border(1.dp, Palette.Hairline, shape), contentAlignment = Alignment.Center) {
            content(if (state.focused) Color.White else Palette.Label)
        }
    }
}
