package app.orchard.tv.ui.home

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment.Companion.Center
import app.orchard.tv.HomeViewModel
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.Overlay
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 星空首页：背景是一张星空图，应用图标裁圆后散布在屏幕上，方向键按「该方向上最近的一个」跳焦点。
 * 布局只影响首页的样子，经典布局仍在，切换在控制中心里。
 */
@Composable
fun StarfieldHome(
    vm: HomeViewModel,
    onLaunch: (AppEntry, androidx.compose.ui.geometry.Rect?) -> Unit,
) {
    val apps = vm.apps
    val now by rememberNow()
    val context = LocalContext.current
    val starfield = rememberStarfield(context)
    var index by remember(apps) { mutableIntStateOf(0) }
    val safe = if (apps.isEmpty()) 0 else index.coerceIn(0, apps.lastIndex)
    val spots = remember(apps) { phyllotaxis(apps.size) }
    val req = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(apps.size) {
        if (apps.isNotEmpty()) runCatching { req.requestFocus() }
    }

    // 漂浮：每颗图标按自己的相位慢慢上下浮，幅度小、周期错开，看着是活的但不抢戏。
    val drift = androidx.compose.animation.core.rememberInfiniteTransition(label = "drift")
    val phase by drift.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "phase",
    )

    Box(Modifier.fillMaxSize()) {
        // 背景：星空布局就是星空，壁纸只管经典布局。
        val backdrop = starfield
        backdrop?.let {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
            }
        }

        // 图标
        Canvas(Modifier.fillMaxSize()) {
            for (i in apps.indices) {
                val p = spots[i]
                val focused = i == safe
                val d = if (focused) 132f else 84f
                // 每颗一个相位，周期也错开（用序号取模），像在太空里慢慢飘。
                val t = phase + i * 0.7f
                val bob = sin(t.toDouble()).toFloat() * size.height * 0.012f +
                    sin((t * 0.63f).toDouble()).toFloat() * size.height * 0.006f
                val sway = cos((t * 0.8f).toDouble()).toFloat() * size.width * 0.006f
                val cx = p.x * size.width + sway
                val cy = p.y * size.height + bob
                val half = d / 2f
                drawCircle(Color.White.copy(alpha = if (focused) 0.22f else 0.10f), radius = half + if (focused) 6f else 2f, center = Offset(cx, cy), blendMode = androidx.compose.ui.graphics.BlendMode.SrcOver)
                val art = apps[i].art.back
                // 裁成圆形：图标原本是横幅/方块，直接画会是方的。
                val circle = androidx.compose.ui.graphics.Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            left = cx - half, top = cy - half, right = cx + half, bottom = cy + half,
                        ),
                    )
                }
                clipPath(circle) {
                    drawImage(
                        image = art,
                        srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                        srcSize = androidx.compose.ui.unit.IntSize(art.width, art.height),
                        dstOffset = androidx.compose.ui.unit.IntOffset((cx - half).toInt(), (cy - half).toInt()),
                        dstSize = androidx.compose.ui.unit.IntSize(d.toInt(), d.toInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                }
            }
        }

        // 时钟与天气
        ShelfClock(now, Modifier.align(Alignment.TopStart).padding(start = 46.dp, top = 30.dp))

        // 焦点应用的名字
        apps.getOrNull(safe)?.let { app ->
            BasicText(
                app.label,
                style = androidx.compose.ui.text.TextStyle(color = Color.White),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 42.dp),
            )
        }

        // 按键：方向键找最近的邻居，确定启动，菜单键开控制中心
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(req)
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val dir = when (e.key) {
                        Key.DirectionLeft -> Offset(-1f, 0f)
                        Key.DirectionRight -> Offset(1f, 0f)
                        Key.DirectionUp -> Offset(0f, -1f)
                        Key.DirectionDown -> Offset(0f, 1f)
                        else -> null
                    }
                    when {
                        dir != null -> {
                            if (apps.size > 1) index = neighbour(spots, safe, dir)
                            true
                        }
                        e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                            apps.getOrNull(safe)?.let { app ->
                                if (app.folder != null) vm.overlay = Overlay.Folder(app.packageName)
                                else onLaunch(app, null)
                            }
                            true
                        }
                        e.key == Key.Menu -> {
                            vm.overlay = Overlay.ControlCenter()
                            true
                        }
                        else -> false
                    }
                }
                .focusable(),
        )
    }
}

/** 黄金角螺旋：越靠外越松，屏幕上看着像散布，位置稳定不重叠。 */
private fun phyllotaxis(n: Int): List<Offset> {
    if (n <= 0) return emptyList()
    val golden = PI * (3.0 - kotlin.math.sqrt(5.0))
    return (0 until n).map { i ->
        val r = 0.10f + 0.052f * sqrt(i.toFloat())
        val a = i * golden.toFloat()
        val x = 0.5f + r * cos(a) * 1.25f
        val y = 0.5f + r * sin(a) * 0.80f
        Offset(x.coerceIn(0.06f, 0.94f), y.coerceIn(0.14f, 0.86f))
    }
}

/** [dir] 方向上离得最近的一个（投影最大、偏离最小）。 */
private fun neighbour(spots: List<Offset>, from: Int, dir: Offset): Int {
    val origin = spots.getOrNull(from) ?: return from
    var best = from
    var bestScore = Float.MAX_VALUE
    for (i in spots.indices) {
        if (i == from) continue
        val d = spots[i] - origin
        val along = d.x * dir.x + d.y * dir.y
        if (along <= 0.01f) continue
        val across = kotlin.math.abs(d.x * dir.y - d.y * dir.x)
        val score = along + across * 2.2f
        if (score < bestScore) { bestScore = score; best = i }
    }
    return best
}

/** 星空背景图，从 assets 读一次。 */
@Composable
private fun rememberStarfield(context: android.content.Context): ImageBitmap? =
    remember {
        runCatching {
            context.assets.open("starfield/night.jpg").use { input ->
                val bitmap = android.graphics.BitmapFactory.decodeStream(input)
                bitmap.asImageBitmap()
            }
        }.getOrNull()
    }


