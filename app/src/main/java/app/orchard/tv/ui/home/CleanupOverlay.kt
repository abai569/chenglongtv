package app.orchard.tv.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type

/**
 * The screen shown while Home ends the background apps, and for a moment after it says what came
 * back. A toast said nothing while it worked, and the owner pointed at another launcher's spinner
 * and asked for the same (1.2.9).
 *
 * [freedMb] is null while the cleanup runs, and how much memory came back once it is done — zero or
 * below meaning there was nothing worth ending.
 */
@Composable
fun CleanupOverlay(visible: Boolean, freedMb: Int?, restricted: Boolean = false) {
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(220))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                // Nothing behind is pressable while the screen is up: a second press would start a
                // second cleanup under the first.
                .consumeTaps(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .width(360.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF243244), Color(0xFF16202C))))
                    .padding(vertical = 34.dp, horizontal = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val done = freedMb != null
                GlyphRing(done)
                Spacer(Modifier.height(20.dp))
                BasicText(
                    text = stringResource(if (done) R.string.cleanup_done else R.string.cleanup_running),
                    style = Type.Title.copy(color = Color.White, textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = when {
                        !done -> stringResource(R.string.cleanup_hint)
                        restricted && (freedMb ?: 0) < 5 -> stringResource(R.string.cleanup_android14_limited)
                        freedMb != null && freedMb < 5 -> stringResource(R.string.notice_nothing_cleaned)
                        else -> stringResource(R.string.cleanup_freed, freedMb ?: 0)
                    },
                    style = Type.Callout.copy(
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
    }
}

/** The round gauge: turning while the cleanup runs, a green tick once it is done. */
@Composable
private fun GlyphRing(done: Boolean) {
    val spin = rememberInfiniteTransition(label = "cleanup-spin")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing)),
        label = "cleanup-angle",
    )
    val tickAlpha by animateFloatAsState(if (done) 1f else 0f, tween(220, easing = Motion.EaseOut), label = "cleanup-tick")
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().rotate(if (done) 0f else angle)) {
            val inset = 6.dp.toPx()
            // The track, then a bright arc over it: the arc is what reads as movement.
            drawArc(
                color = Color.White.copy(alpha = 0.16f),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = if (done) Palette.Green else Color(0xFF7FD4FF),
                startAngle = if (done) 0f else 20f,
                sweepAngle = if (done) 360f else 110f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        // The same bin the action row wears, so the screen and the button read as one thing.
        GlyphIcon(Glyph.Trash, Color.White.copy(alpha = 1f), 34.dp)
        if (tickAlpha > 0.01f) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.BottomEnd) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Palette.Green),
                    contentAlignment = Alignment.Center,
                ) {
                    GlyphIcon(Glyph.Check, Color(0xFF10331C), 18.dp)
                }
            }
        }
    }
}
