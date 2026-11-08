package app.orchard.tv.ui.home

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orchard.tv.R
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** The rounded face of the digits: the nearest thing to the round sans on every Android TV. */
private val FlipFace = FontFamily.SansSerif

/** Black card, white digits, one step above it for the card's own edges. */
private val CardColor = Color(0xFF0B0B0D)
private val CardEdge = Color(0xFF1C1C20)
private val DigitColor = Color(0xFFF7F7F7)

/**
 * The flip-clock screensaver: the time as four cards, each split along the middle, the top half
 * falling away as the minute turns. Under it, one quiet line: the date, the place, the reading.
 *
 * Only the turn animates, in about a third of a second; the rest of the minute nothing moves, so a
 * low-RAM box has nothing to draw while the screen is idle.
 */
@Composable
fun FlipClockSaver(now: LocalDateTime) {
    val minute = now.withSecond(0).withNano(0)
    // The time as it was before this minute, for the card that is turning.
    val previous = remember(minute) { minute.minusMinutes(1) }
    var shown by remember { mutableStateOf(minute) }
    val turn = remember { Animatable(0f) }

    LaunchedEffect(minute) {
        if (shown != minute) {
            // Only a minute that actually changed turns; the first one is placed, not flipped.
            turn.snapTo(0f)
            turn.animateTo(1f, tween(FLIP_MS, easing = LinearEasing), )
            shown = minute
            turn.snapTo(0f)
        }
    }

    // What each card shows: the minute being left while it turns, then the minute arrived.
    val face = if (turn.value > 0f) previous else shown
    val digits = "%02d%02d".format(face.hour, face.minute)

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val short = maxWidth < maxHeight
        val cardW = if (short) maxWidth * 0.16f else maxWidth * 0.115f
        val cardH = cardW * 1.42f
        val gap = cardW * 0.09f

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DigitCard(digits[0], turn.value, cardW, cardH)
                Spacer(Modifier.width(gap))
                DigitCard(digits[1], turn.value, cardW, cardH)
                // The colon: two small squares, as on the paper clocks.
                Spacer(Modifier.width(gap * 1.6f))
                Colon(cardW, cardH)
                Spacer(Modifier.width(gap * 1.6f))
                DigitCard(digits[2], turn.value, cardW, cardH, delay = 0.12f)
                Spacer(Modifier.width(gap))
                DigitCard(digits[3], turn.value, cardW, cardH, delay = 0.12f)
            }
            Spacer(Modifier.height(cardH * 0.16f))
            UnderLine(previous = previous, now = minute, turning = turn.value > 0f)
        }
    }
}

/** How long a card takes to fall; the second pair starts a little later, as on the paper clocks. */
private const val FLIP_MS = 340

@Composable
private fun DigitCard(digit: Char, turn: Float, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, delay: Float = 0f) {
    val local = ((turn - delay) / (1f - delay)).coerceIn(0f, 1f)
    Box(
        Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(width * 0.09f))
            .background(CardColor),
    ) {
        // The whole digit, drawn once per half by clipping the card's two halves.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // The top half tips away, its bottom edge the hinge.
                    val fall = (local * 2f).coerceIn(0f, 1f)
                    if (fall < 1f) {
                        alpha = 1f - fall * 0.55f
                        rotationX = -88f * fall
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
                },
        ) {
            DigitFace(digit, width, height)
        }
        // The card's own shading: darker above the fold, a thin bright seam along it.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.045f),
                    0.5f to Color.Transparent,
                    0.5f to Color.Black.copy(alpha = 0.28f),
                    1f to Color.Black.copy(alpha = 0.10f),
                ),
            )
            val seam = size.height / 2f
            drawRect(CardEdge, Offset(0f, seam - size.height * 0.004f), Size(size.width, size.height * 0.008f))
        }
    }
}

@Composable
private fun DigitFace(digit: Char, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val sizePx = with(density) { height.toPx() }
    val widthPx = with(density) { width.toPx() }
    // The digit as a plain Android paint, so its ink box can be measured in the card's own pixels:
    // a Compose text layout only offers the line box, whose ascent and descent are far taller than
    // a digit.
    val paint = remember(sizePx) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            textSize = sizePx * 0.98f
            color = android.graphics.Color.WHITE
        }
    }
    val text = digit.toString()
    val textWidth = remember(paint, digit) { paint.measureText(text) }
    val baseline = remember(digit, paint, widthPx, sizePx) {
        baselineToCentre(digit, paint, widthPx, sizePx, textWidth)
    }
    Canvas(Modifier.fillMaxSize()) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText(text, (size.width - textWidth) / 2f, baseline, paint)
        }
    }
}

/**
 * Where to put the baseline so the digit's ink is centred in a card [cardWidth]×[cardHeight].
 *
 * The measurement is made in the card's own coordinates: a bitmap of the card's size, the digit
 * painted on it at some baseline, then the first and last rows that carry a pixel are found. The
 * distance between that ink's middle and the card's middle is the shift to apply — no metric of the
 * font is involved, because ascent and descent are far taller than a digit and put the number
 * off-centre twice before (1.1.8, 1.1.9).
 */
private fun baselineToCentre(digit: Char, paint: android.graphics.Paint, cardWidth: Float, cardHeight: Float, textWidth: Float): Float {
    // A bitmap of the card, so every y read back is a y of the card.
    val w = cardWidth.toInt().coerceAtLeast(8)
    val h = cardHeight.toInt().coerceAtLeast(8)
    val baselineInCard = h / 2f - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
    val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ALPHA_8)
    try {
        android.graphics.Canvas(bitmap).drawText(digit.toString(), (w - textWidth) / 2f, baselineInCard, paint)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var top = -1
        var bottom = -1
        for (y in 0 until h) {
            var any = false
            for (x in 0 until w) if (pixels[y * w + x] != 0) { any = true; break }
            if (any) { if (top < 0) top = y; bottom = y }
        }
        // Nothing drawn (a font without this digit): the line box's own middle, as a fallback.
        if (top < 0 || bottom <= top) return baselineInCard
        // The same card coordinates: move the baseline by what is left to close.
        return baselineInCard + (h / 2f - (top + bottom) / 2f)
    } finally {
        bitmap.recycle()
    }
}

@Composable
private fun Colon(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    val dot = width * 0.16f
    Column(Modifier.height(height), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(dot).height(dot).clip(RoundedCornerShape(50)).background(DigitColor.copy(alpha = 0.85f)))
        Spacer(Modifier.height(height * 0.22f))
        Box(Modifier.width(dot).height(dot).clip(RoundedCornerShape(50)).background(DigitColor.copy(alpha = 0.85f)))
    }
}

/** Date, place and reading, one line under the cards; it turns to the new minute with them. */
@Composable
private fun UnderLine(previous: LocalDateTime, now: LocalDateTime, turning: Boolean) {
    val at = if (turning) previous else now
    // Configuration.locales 是 API 24+；5.x 上取 locale（已废弃但可用）。
    val conf = LocalConfiguration.current
    @Suppress("DEPRECATION")
    val locale = if (Build.VERSION.SDK_INT >= 24) conf.locales[0] ?: Locale.getDefault() else conf.locale ?: Locale.getDefault()
    val date = remember(at, locale) {
        val month = at.monthValue
        val day = at.dayOfMonth
        val weekday = at.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale)
        if (locale.language == "zh") "${month}月${day}日 $weekday" else at.format(DateTimeFormatter.ofPattern("d MMMM", locale)) + " " + weekday
    }
    val lunar = remember(at, locale) { if (locale.language == "zh") Lunar.text(at.toLocalDate()) else null }
    val reading = Weather.now
    val place = Weather.place
    val parts = mutableListOf<String>()
    parts += date
    if (lunar != null) parts += lunar
    if (place != null) parts += place
    if (reading != null) {
        parts += "${reading.celsius}°"
        parts += stringResource(conditionName(reading.kind))
    }
    BasicText(
        text = parts.joinToString("  ·  "),
        style = TextStyle(
            fontFamily = FlipFace,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            color = Color.White.copy(alpha = 0.62f),
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
    )
}

private fun conditionName(kind: WeatherKind): Int = when (kind) {
    WeatherKind.Clear -> R.string.weather_clear
    WeatherKind.PartlyCloudy -> R.string.weather_partly_cloudy
    WeatherKind.Cloudy -> R.string.weather_cloudy
    WeatherKind.Fog -> R.string.weather_fog
    WeatherKind.Rain -> R.string.weather_rain
    WeatherKind.Snow -> R.string.weather_snow
    WeatherKind.Thunder -> R.string.weather_thunder
}
