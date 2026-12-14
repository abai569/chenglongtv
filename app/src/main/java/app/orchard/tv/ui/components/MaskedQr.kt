package app.orchard.tv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.orchard.tv.ui.theme.Palette

/**
 * A QR code shown right away（户主 2026-12-03：遮罩去掉，打开直接显示）. White rounded plate,
 * the code drawn as soon as it exists; the focus ring is kept so the remote still shows where it is.
 */
@Composable
fun MaskedQr(
    qr: ImageBitmap?,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    /** Where focus starts, so a remote reaches the code without hunting for it. */
    focusRequester: FocusRequester? = null,
    /** Text shown while the QR is loading or when it could not be generated. */
    placeholder: String? = null,
) {
    Pressable(
        onClick = {},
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
            if (qr != null) {
                Image(
                    bitmap = qr,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                )
            } else if (placeholder != null) {
                BasicText(
                    placeholder,
                    style = app.orchard.tv.ui.theme.Type.Caption.copy(
                        color = Color.DarkGray,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    ),
                    modifier = Modifier.padding(18.dp),
                )
            }
        }
    }
}
