package app.orchard.tv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import kotlinx.coroutines.delay

/**
 * A QR code that is hidden until it is asked for.
 *
 * The owner records the screen to make material, and a QR code sitting there means masking it in
 * every take. Covered, the box shows a soft pattern and a line of instructions; pressing it draws
 * the code, which goes away again after [holdMs] without a press. The address beside it is left
 * readable: it has to be typed by hand when the phone cannot scan.
 */
@Composable
fun MaskedQr(
    qr: ImageBitmap?,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    holdMs: Long = 20_000L,
    /** Where focus starts, so a remote reaches the code without hunting for it. */
    focusRequester: FocusRequester? = null,
) {
    var revealed by remember { mutableStateOf(false) }
    // Hidden again on its own: a code left up is exactly what the owner ends up masking by hand.
    LaunchedEffect(revealed) {
        if (!revealed) return@LaunchedEffect
        delay(holdMs)
        revealed = false
    }
    Pressable(
        onClick = { revealed = !revealed },
        focusRequester = focusRequester,
        focusedScale = 1.04f,
        modifier = modifier,
    ) { state ->
        val shape = RoundedCornerShape(corner)
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(Color.White)
                // A plain white square on a dark panel gives no sign that a remote has reached it.
                .then(if (state.focused) Modifier.border(2.dp, Palette.Focus, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (revealed && qr != null) {
                Image(
                    bitmap = qr,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                )
            } else {
                // Cover: a light checker, so it reads as "something hidden here" rather than as a
                // broken code, with the way to show it written on it.
                CheckerBoard(Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(
                        text = stringResource(R.string.qr_hidden),
                        style = Type.Caption.copy(
                            color = if (state.focused) Palette.OnFocus else Color(0xFF5B5B60),
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }
    }
}

/** The cover's pattern: two greys in a checker, drawn rather than loaded. */
@Composable
private fun CheckerBoard(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val cell = 12.dp.toPx()
        val light = Color(0xFFEDEDEF)
        val dark = Color(0xFFF8F8FA)
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = 0f
            var col = row
            while (x < size.width) {
                drawRect(if (col % 2 == 0) light else dark, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(cell, cell))
                x += cell
                col++
            }
            y += cell
            row++
        }
    }
}
